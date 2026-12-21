/**
 * Approved Tag Identity Policy (1:1 parity with Android v1.1.0 `TagIdentity.kt`):
 * - Display name trims leading and trailing whitespace while preserving original spelling.
 * - Identity key trims leading/trailing whitespace and folds ONLY ASCII 'A'..'Z' to 'a'..'z'.
 *   Non-ASCII characters, accents/diacritics, and internal whitespace are preserved verbatim.
 * - Scope key is "" for Global tags (`spaceId == null`) and the owning `spaceId` for Local tags.
 */

export const GLOBAL_SCOPE_KEY = "";

export interface ScopedTagLike {
  id: string;
  name: string;
  spaceId?: string | null;
  normalizedKey?: string | null;
  scopeKey?: string | null;
  createdAt?: string | Date;
}

export function normalizeDisplayName(raw: string): string {
  return raw.trim();
}

export function normalizeTagKey(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return "";
  let out = "";
  for (let i = 0; i < trimmed.length; i += 1) {
    const code = trimmed.charCodeAt(i);
    if (code >= 65 && code <= 90) {
      out += String.fromCharCode(code + 32);
    } else {
      out += trimmed[i];
    }
  }
  return out;
}

export function tagScopeKey(spaceId: string | null | undefined): string {
  const trimmed = spaceId?.trim();
  return trimmed && trimmed.length > 0 ? trimmed : GLOBAL_SCOPE_KEY;
}

function effectiveNormalizedKey(tag: ScopedTagLike): string {
  return tag.normalizedKey && tag.normalizedKey.length > 0
    ? tag.normalizedKey
    : normalizeTagKey(tag.name);
}

/**
 * Returns tags visible within `spaceId`: local tags for that space plus global tags.
 * When both a local tag and a global tag share the same normalized key,
 * the local tag takes precedence for that space.
 */
export function visibleTagsForSpace<T extends ScopedTagLike>(
  tags: T[],
  spaceId: string | null | undefined,
): T[] {
  const localScope = tagScopeKey(spaceId);
  const localTags = localScope ? tags.filter((t) => tagScopeKey(t.spaceId) === localScope) : [];
  const localKeys = new Set(localTags.map(effectiveNormalizedKey));
  const globalTags = tags.filter(
    (t) => tagScopeKey(t.spaceId) === GLOBAL_SCOPE_KEY && !localKeys.has(effectiveNormalizedKey(t)),
  );

  return [...localTags, ...globalTags].sort((a, b) => {
    const scopeDiff = (a.spaceId ? 0 : 1) - (b.spaceId ? 0 : 1);
    if (scopeDiff !== 0) return scopeDiff;
    const keyDiff = effectiveNormalizedKey(a).localeCompare(effectiveNormalizedKey(b));
    if (keyDiff !== 0) return keyDiff;
    const aTime = a.createdAt ? new Date(a.createdAt).getTime() : 0;
    const bTime = b.createdAt ? new Date(b.createdAt).getTime() : 0;
    return aTime - bTime;
  });
}

/**
 * Resolves an existing tag matching `rawName` inside `spaceId`,
 * preferring a local tag over a global tag with the same normalized key.
 */
export function findBestTagMatchForSpace<T extends ScopedTagLike>(
  tags: T[],
  rawName: string,
  spaceId: string | null | undefined,
): T | null {
  const key = normalizeTagKey(rawName);
  if (!key) return null;
  const localScope = tagScopeKey(spaceId);
  if (localScope) {
    const localMatch = tags.find(
      (t) => tagScopeKey(t.spaceId) === localScope && effectiveNormalizedKey(t) === key,
    );
    if (localMatch) return localMatch;
  }
  return (
    tags.find(
      (t) => tagScopeKey(t.spaceId) === GLOBAL_SCOPE_KEY && effectiveNormalizedKey(t) === key,
    ) ?? null
  );
}
