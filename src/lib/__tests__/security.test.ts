import { afterEach, describe, expect, it } from "vitest";
import { sanitizeHexColor, sanitizeSafeUrl, validateCsrfOrigin } from "../security";
import { createSessionToken, isRequestAuthenticated, isVaultLockEnabled, verifyPasscode, verifySessionToken } from "../auth";

describe("sanitizeSafeUrl", () => {
  it("allows http, https, mailto, relative paths, and anchors", () => {
    expect(sanitizeSafeUrl("https://example.com/docs")).toBe("https://example.com/docs");
    expect(sanitizeSafeUrl("http://localhost:3000/test")).toBe("http://localhost:3000/test");
    expect(sanitizeSafeUrl("mailto:user@example.com")).toBe("mailto:user@example.com");
    expect(sanitizeSafeUrl("/uploads/cover.png")).toBe("/uploads/cover.png");
    expect(sanitizeSafeUrl("#section-1")).toBe("#section-1");
  });

  it("blocks dangerous schemes and protocol-relative URLs", () => {
    expect(sanitizeSafeUrl("javascript:alert(1)")).toBeNull();
    expect(sanitizeSafeUrl("JavaScript:alert(1)")).toBeNull();
    expect(sanitizeSafeUrl("vbscript:msgbox(1)")).toBeNull();
    expect(sanitizeSafeUrl("data:text/html,<script>alert(1)</script>")).toBeNull();
    expect(sanitizeSafeUrl("//evil.example.com/phish")).toBeNull();
    expect(sanitizeSafeUrl("   ")).toBeNull();
  });

  it("allows data:image/* only when allowDataImage is true", () => {
    const img = "data:image/png;base64,iVBORw0KGgo=";
    expect(sanitizeSafeUrl(img)).toBeNull();
    expect(sanitizeSafeUrl(img, { allowDataImage: true })).toBe(img);
    expect(sanitizeSafeUrl("data:image/svg+xml;base64,PHN2Zz4=", { allowDataImage: true })).toBeNull();
  });
});

describe("sanitizeHexColor", () => {
  it("returns valid 6-digit hex or fallback", () => {
    expect(sanitizeHexColor("#4F46E5")).toBe("#4F46E5");
    expect(sanitizeHexColor("red", "#000000")).toBe("#000000");
    expect(sanitizeHexColor("#fff")).toBe("#4F46E5");
  });
});

describe("validateCsrfOrigin", () => {
  it("allows safe GET requests regardless of Origin", () => {
    const req = new Request("https://vault.example.com/api/entries", {
      method: "GET",
      headers: { origin: "https://other.example.com", host: "vault.example.com" },
    });
    expect(validateCsrfOrigin(req)).toEqual({ ok: true });
  });

  it("allows same-origin POST requests", () => {
    const req = new Request("https://vault.example.com/api/entries", {
      method: "POST",
      headers: { origin: "https://vault.example.com", host: "vault.example.com" },
    });
    expect(validateCsrfOrigin(req)).toEqual({ ok: true });
  });

  it("rejects cross-origin POST requests", () => {
    const req = new Request("https://vault.example.com/api/entries", {
      method: "POST",
      headers: { origin: "https://evil.example.com", host: "vault.example.com" },
    });
    expect(validateCsrfOrigin(req).ok).toBe(false);
  });
});

describe("Vault Passcode Lock & Session Tokens", () => {
  const originalPasscode = process.env.VAULT_PASSCODE;
  const originalSecret = process.env.VAULT_SESSION_SECRET;

  afterEach(() => {
    if (originalPasscode === undefined) delete process.env.VAULT_PASSCODE;
    else process.env.VAULT_PASSCODE = originalPasscode;
    if (originalSecret === undefined) delete process.env.VAULT_SESSION_SECRET;
    else process.env.VAULT_SESSION_SECRET = originalSecret;
  });

  it("stays unlocked when VAULT_PASSCODE is unset", () => {
    delete process.env.VAULT_PASSCODE;
    expect(isVaultLockEnabled()).toBe(false);
    const req = new Request("https://vault.example.com/api/entries");
    expect(isRequestAuthenticated(req)).toBe(true);
  });

  it("verifies passcode and signed session tokens when VAULT_PASSCODE is set", () => {
    process.env.VAULT_PASSCODE = "super-secret-pass-42";
    process.env.VAULT_SESSION_SECRET = "0123456789abcdef0123456789abcdef";

    expect(isVaultLockEnabled()).toBe(true);
    expect(verifyPasscode("super-secret-pass-42")).toBe(true);
    expect(verifyPasscode("wrong-pass")).toBe(false);

    const now = Date.now();
    const token = createSessionToken(now, 60);
    expect(verifySessionToken(token, now)).toBe(true);
    expect(verifySessionToken(token, now + 61_000)).toBe(false);
    expect(verifySessionToken(`${token}x`, now)).toBe(false);

    const unauthReq = new Request("https://vault.example.com/api/entries");
    expect(isRequestAuthenticated(unauthReq)).toBe(false);

    const authReq = new Request("https://vault.example.com/api/entries", {
      headers: { cookie: `myvault_session=${encodeURIComponent(token)}` },
    });
    expect(isRequestAuthenticated(authReq)).toBe(true);
  });
});
