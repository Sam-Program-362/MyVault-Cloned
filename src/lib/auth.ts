import crypto from "node:crypto";
import { validateCsrfOrigin } from "./security";

export const SESSION_COOKIE_NAME = "myvault_session";
const SESSION_MAX_AGE_SECONDS = 60 * 60 * 24 * 30; // 30 days
const SCRYPT_KEYLEN = 32;
const PASSCODE_SALT = crypto.createHash("sha256").update("myvault-passcode-salt-v1").digest();

const LOGIN_RATE_LIMIT_MAX = 8;
const LOGIN_RATE_LIMIT_WINDOW_MS = 60_000;
const LOGIN_RATE_LIMIT_MAX_ENTRIES = 1000;

let cachedPasscode: string | null = null;
let cachedExpectedHash: Buffer | null = null;

const loginAttempts = new Map<string, number[]>();

function getPasscode(): string | null {
  const value = process.env.VAULT_PASSCODE?.trim();
  return value && value.length > 0 ? value : null;
}

function getSessionSecret(): string {
  const explicit = process.env.VAULT_SESSION_SECRET?.trim();
  if (explicit && explicit.length >= 16) return explicit;
  // Derive a deterministic fallback key from VAULT_PASSCODE so single-var deployments still work securely.
  const passcode = getPasscode() ?? "myvault-unlocked-local-secret";
  return crypto.createHash("sha256").update(`myvault-session-v1:${passcode}`).digest("hex");
}

function scryptAsync(input: string, salt: Buffer, keylen: number): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    crypto.scrypt(input, salt, keylen, (err, derivedKey) => {
      if (err) reject(err);
      else resolve(derivedKey);
    });
  });
}

async function getExpectedHashAsync(configured: string): Promise<Buffer> {
  if (cachedPasscode === configured && cachedExpectedHash) {
    return cachedExpectedHash;
  }
  const derived = await scryptAsync(configured, PASSCODE_SALT, SCRYPT_KEYLEN);
  cachedPasscode = configured;
  cachedExpectedHash = derived;
  return derived;
}

function getExpectedHashSync(configured: string): Buffer {
  if (cachedPasscode === configured && cachedExpectedHash) {
    return cachedExpectedHash;
  }
  const derived = crypto.scryptSync(configured, PASSCODE_SALT, SCRYPT_KEYLEN);
  cachedPasscode = configured;
  cachedExpectedHash = derived;
  return derived;
}

export function isVaultLockEnabled(): boolean {
  return getPasscode() !== null;
}

/**
 * Verifies a user-supplied passcode against VAULT_PASSCODE using scrypt + constant-time compare.
 */
export function verifyPasscode(candidate: string): boolean {
  const configured = getPasscode();
  if (!configured) return true;
  if (typeof candidate !== "string" || candidate.length === 0) return false;

  const expectedHash = getExpectedHashSync(configured);
  const actualHash = crypto.scryptSync(candidate, PASSCODE_SALT, SCRYPT_KEYLEN);
  return crypto.timingSafeEqual(expectedHash, actualHash);
}

/**
 * Async passcode verification using non-blocking scrypt and cached configured key derivation.
 */
export async function verifyPasscodeAsync(candidate: string): Promise<boolean> {
  const configured = getPasscode();
  if (!configured) return true;
  if (typeof candidate !== "string" || candidate.length === 0) return false;

  const expectedHash = await getExpectedHashAsync(configured);
  const actualHash = await scryptAsync(candidate, PASSCODE_SALT, SCRYPT_KEYLEN);
  return crypto.timingSafeEqual(expectedHash, actualHash);
}

export function getClientIp(request: Request): string {
  const forwarded = request.headers.get("x-forwarded-for");
  if (forwarded) {
    const first = forwarded.split(",")[0]?.trim();
    if (first) return first;
  }
  const realIp = request.headers.get("x-real-ip")?.trim();
  if (realIp) return realIp;
  return "unknown";
}

function pruneExpiredAttempts(timestamps: number[], nowMs: number): number[] {
  const cutoff = nowMs - LOGIN_RATE_LIMIT_WINDOW_MS;
  return timestamps.filter((t) => t > cutoff);
}

function enforceRateLimitMapBound(nowMs: number): void {
  if (loginAttempts.size <= LOGIN_RATE_LIMIT_MAX_ENTRIES) return;
  for (const [key, timestamps] of loginAttempts.entries()) {
    const active = pruneExpiredAttempts(timestamps, nowMs);
    if (active.length === 0) loginAttempts.delete(key);
    else loginAttempts.set(key, active);
  }
  if (loginAttempts.size > LOGIN_RATE_LIMIT_MAX_ENTRIES) {
    const oldestKey = loginAttempts.keys().next().value;
    if (oldestKey !== undefined) loginAttempts.delete(oldestKey);
  }
}

export function checkLoginRateLimit(
  key: string,
  nowMs = Date.now(),
): { allowed: boolean; retryAfterSeconds: number } {
  const existing = loginAttempts.get(key);
  if (!existing || existing.length === 0) {
    return { allowed: true, retryAfterSeconds: 0 };
  }
  const active = pruneExpiredAttempts(existing, nowMs);
  if (active.length === 0) {
    loginAttempts.delete(key);
    return { allowed: true, retryAfterSeconds: 0 };
  }
  loginAttempts.set(key, active);
  if (active.length >= LOGIN_RATE_LIMIT_MAX) {
    const retryMs = Math.max(1000, active[0] + LOGIN_RATE_LIMIT_WINDOW_MS - nowMs);
    return { allowed: false, retryAfterSeconds: Math.ceil(retryMs / 1000) };
  }
  return { allowed: true, retryAfterSeconds: 0 };
}

export function recordLoginFailure(key: string, nowMs = Date.now()): void {
  const active = pruneExpiredAttempts(loginAttempts.get(key) ?? [], nowMs);
  active.push(nowMs);
  loginAttempts.set(key, active);
  enforceRateLimitMapBound(nowMs);
}

export function clearLoginFailures(key: string): void {
  loginAttempts.delete(key);
}

export function resetLoginRateLimits(): void {
  loginAttempts.clear();
}

/**
 * Signs an opaque session token (`v1.<exp>.<nonce>.<hmac>`).
 */
export function createSessionToken(nowMs = Date.now(), maxAgeSeconds = SESSION_MAX_AGE_SECONDS): string {
  const exp = Math.floor(nowMs / 1000) + maxAgeSeconds;
  const nonce = crypto.randomBytes(16).toString("hex");
  const payload = `v1.${exp}.${nonce}`;
  const sig = crypto.createHmac("sha256", getSessionSecret()).update(payload).digest("base64url");
  return `${payload}.${sig}`;
}

export function verifySessionToken(token: string | null | undefined, nowMs = Date.now()): boolean {
  if (!token || typeof token !== "string") return false;
  const parts = token.split(".");
  if (parts.length !== 4 || parts[0] !== "v1") return false;

  const [version, expStr, nonce, providedSig] = parts;
  if (!/^\d+$/.test(expStr) || !/^[0-9a-f]{32}$/.test(nonce) || !providedSig) return false;

  const exp = Number(expStr);
  if (!Number.isSafeInteger(exp) || exp <= Math.floor(nowMs / 1000)) return false;

  const payload = `${version}.${expStr}.${nonce}`;
  const expectedSig = crypto.createHmac("sha256", getSessionSecret()).update(payload).digest("base64url");

  const providedBuf = Buffer.from(providedSig, "utf8");
  const expectedBuf = Buffer.from(expectedSig, "utf8");
  if (providedBuf.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(providedBuf, expectedBuf);
}

export function readCookie(request: Request, name: string): string | null {
  const raw = request.headers.get("cookie");
  if (!raw) return null;
  for (const part of raw.split(";")) {
    const eq = part.indexOf("=");
    if (eq === -1) continue;
    const key = part.slice(0, eq).trim();
    if (key === name) {
      try {
        return decodeURIComponent(part.slice(eq + 1).trim());
      } catch {
        return null;
      }
    }
  }
  return null;
}

export function isRequestAuthenticated(request: Request): boolean {
  if (!isVaultLockEnabled()) return true;
  const token = readCookie(request, SESSION_COOKIE_NAME);
  return verifySessionToken(token);
}

export function buildSessionCookieHeader(token: string, maxAgeSeconds = SESSION_MAX_AGE_SECONDS): string {
  const parts = [
    `${SESSION_COOKIE_NAME}=${encodeURIComponent(token)}`,
    `Path=/`,
    `Max-Age=${maxAgeSeconds}`,
    `HttpOnly`,
    `SameSite=Lax`,
  ];
  if (process.env.NODE_ENV === "production") parts.push("Secure");
  return parts.join("; ");
}

export function buildClearSessionCookieHeader(): string {
  return buildSessionCookieHeader("", 0);
}

/**
 * Combined CSRF + single-owner session guard for API route handlers.
 * Returns a 401/403 Response if rejected, or `null` when allowed.
 */
export function guardApiRequest(request: Request): Response | null {
  const csrf = validateCsrfOrigin(request);
  if (!csrf.ok) {
    return Response.json({ error: csrf.reason }, { status: 403 });
  }
  if (!isRequestAuthenticated(request)) {
    return Response.json({ error: "Vault is locked" }, { status: 401 });
  }
  return null;
}
