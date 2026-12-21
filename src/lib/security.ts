const HEX_COLOR_RE = /^#[0-9a-fA-F]{6}$/;

/**
 * Validates and sanitizes a URL before placing it in `href` or `src` attributes.
 * Blocks `javascript:`, `vbscript:`, arbitrary `data:` payloads, and protocol-relative bypasses.
 */
export function sanitizeSafeUrl(
  raw: string | null | undefined,
  options: { allowDataImage?: boolean } = {},
): string | null {
  if (!raw) return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;

  // Reject control characters / whitespace obfuscation in schemes.
  if (/[\u0000-\u001f\u007f]/.test(trimmed)) return null;

  // Relative paths & in-page anchors are safe (block protocol-relative `//evil.com`).
  if (trimmed.startsWith("/")) {
    if (trimmed.startsWith("//")) return null;
    return trimmed;
  }
  if (trimmed.startsWith("#")) return trimmed;

  // Explicit data:image/* allowlist only when requested (e.g. embedded covers / exports).
  if (options.allowDataImage && /^data:image\/(png|jpe?g|webp|gif);base64,/i.test(trimmed)) {
    return trimmed;
  }

  try {
    const parsed = new URL(trimmed);
    const protocol = parsed.protocol.toLowerCase();
    if (protocol === "https:" || protocol === "http:" || protocol === "mailto:") {
      return parsed.toString();
    }
    return null;
  } catch {
    return null;
  }
}

export function sanitizeHexColor(raw: string | null | undefined, fallback = "#4F46E5"): string {
  if (!raw) return fallback;
  const trimmed = raw.trim();
  return HEX_COLOR_RE.test(trimmed) ? trimmed : fallback;
}

const MUTATING_METHODS = new Set(["POST", "PUT", "PATCH", "DELETE"]);

/**
 * Validates Origin/Referer against the request Host for mutating HTTP methods (CSRF defense-in-depth).
 * Allows requests with neither Origin nor Referer (e.g. same-origin curl/health checks).
 */
export function validateCsrfOrigin(request: Request): { ok: true } | { ok: false; reason: string } {
  const method = request.method.toUpperCase();
  if (!MUTATING_METHODS.has(method)) return { ok: true };

  const origin = request.headers.get("origin");
  const referer = request.headers.get("referer");
  const host = request.headers.get("x-forwarded-host") ?? request.headers.get("host");

  if (!origin && !referer) return { ok: true };
  if (!host) return { ok: false, reason: "Missing Host header" };

  const allowedHosts = new Set([host.toLowerCase()]);
  const candidate = origin ?? referer ?? "";

  try {
    const parsed = new URL(candidate);
    if (parsed.host.toLowerCase() === host.toLowerCase() || allowedHosts.has(parsed.host.toLowerCase())) {
      return { ok: true };
    }
    return { ok: false, reason: "Cross-origin request rejected" };
  } catch {
    return { ok: false, reason: "Invalid Origin or Referer header" };
  }
}
