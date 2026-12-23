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

const EMOJI_CHAR_RE = /\p{Extended_Pictographic}|\p{Regional_Indicator}/u;

/**
 * Verifies that `raw` is a single user-perceived grapheme cluster containing an emoji
 * (supports ZWJ sequences, skin tones, variation selectors, and regional flag pairs).
 */
export function isSingleGraphemeEmoji(raw: string | null | undefined): boolean {
  if (!raw) return false;
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > 32) return false;
  if (!EMOJI_CHAR_RE.test(trimmed)) return false;
  if (typeof Intl !== "undefined" && "Segmenter" in Intl) {
    const segmenter = new Intl.Segmenter("en", { granularity: "grapheme" });
    const segments = [...segmenter.segment(trimmed)];
    return segments.length === 1;
  }
  return [...trimmed].length <= 4;
}

export function sanitizeSpaceIcon(raw: string | null | undefined, fallback = "📁"): string {
  if (!raw) return fallback;
  const trimmed = raw.trim();
  return isSingleGraphemeEmoji(trimmed) ? trimmed : fallback;
}


const MUTATING_METHODS = new Set(["POST", "PUT", "PATCH", "DELETE"]);

function getConfiguredAllowedHosts(): Set<string> {
  const hosts = new Set<string>();
  for (const envUrl of [process.env.APP_ORIGIN, process.env.NEXT_PUBLIC_APP_URL]) {
    if (!envUrl?.trim()) continue;
    try {
      const parsed = new URL(envUrl.trim());
      if (parsed.host) hosts.add(parsed.host.toLowerCase());
    } catch {
      // Ignore malformed env value
    }
  }
  return hosts;
}

/**
 * Validates Origin/Referer and Sec-Fetch-Site against the canonical host (CSRF defense-in-depth).
 * Does not blindly trust spoofable x-forwarded-host headers.
 */
export function validateCsrfOrigin(request: Request): { ok: true } | { ok: false; reason: string } {
  const method = request.method.toUpperCase();
  if (!MUTATING_METHODS.has(method)) return { ok: true };

  const secFetchSite = request.headers.get("sec-fetch-site")?.toLowerCase().trim();
  if (secFetchSite === "cross-site") {
    return { ok: false, reason: "Cross-site request rejected" };
  }

  const origin = request.headers.get("origin");
  const referer = request.headers.get("referer");

  // Allow non-browser callers lacking Origin, Referer, and cross-site Sec-Fetch-Site.
  if (!origin && !referer) return { ok: true };

  const configuredHosts = getConfiguredAllowedHosts();
  const hostHeader = request.headers.get("host")?.trim().toLowerCase() ?? "";
  const forwardedHost = request.headers.get("x-forwarded-host")?.split(",")[0]?.trim().toLowerCase() ?? "";

  const allowedHosts = new Set<string>(configuredHosts);
  if (hostHeader) allowedHosts.add(hostHeader);
  if (forwardedHost && (!hostHeader || forwardedHost === hostHeader || configuredHosts.has(forwardedHost))) {
    allowedHosts.add(forwardedHost);
  }

  if (allowedHosts.size === 0) {
    return { ok: false, reason: "Missing Host header" };
  }

  const candidate = origin ?? referer ?? "";

  try {
    const parsed = new URL(candidate);
    if (allowedHosts.has(parsed.host.toLowerCase())) {
      return { ok: true };
    }
    return { ok: false, reason: "Cross-origin request rejected" };
  } catch {
    return { ok: false, reason: "Invalid Origin or Referer header" };
  }
}

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: unknown): value is string {
  return typeof value === "string" && UUID_RE.test(value);
}
