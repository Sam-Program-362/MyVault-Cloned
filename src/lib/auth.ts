import crypto from "node:crypto";
import { validateCsrfOrigin } from "./security";

export const SESSION_COOKIE_NAME = "myvault_session";
const SESSION_MAX_AGE_SECONDS = 60 * 60 * 24 * 30; // 30 days
const SCRYPT_KEYLEN = 32;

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

  const salt = crypto.createHash("sha256").update("myvault-passcode-salt-v1").digest();
  const expectedHash = crypto.scryptSync(configured, salt, SCRYPT_KEYLEN);
  const actualHash = crypto.scryptSync(candidate, salt, SCRYPT_KEYLEN);
  return crypto.timingSafeEqual(expectedHash, actualHash);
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
