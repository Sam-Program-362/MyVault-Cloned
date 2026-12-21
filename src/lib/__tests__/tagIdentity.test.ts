import { describe, expect, it } from "vitest";
import {
  findBestTagMatchForSpace,
  GLOBAL_SCOPE_KEY,
  normalizeDisplayName,
  normalizeTagKey,
  tagScopeKey,
  visibleTagsForSpace,
} from "../tagIdentity";

describe("TagIdentity (Android v1.1.0 parity)", () => {
  it("trims display name and folds ONLY ASCII A-Z while preserving accents and internal spaces", () => {
    expect(normalizeDisplayName("  Sprint  Q4  ")).toBe("Sprint  Q4");
    expect(normalizeTagKey("  Sprint  Q4  ")).toBe("sprint  q4");
    expect(normalizeTagKey("Éclair")).toBe("Éclair");
    expect(normalizeTagKey("ÜBER")).toBe("ÜbeR".replace("R", "r"));
    expect(normalizeTagKey("   ")).toBe("");
  });

  it("maps null/blank spaceId to GLOBAL_SCOPE_KEY", () => {
    expect(tagScopeKey(null)).toBe(GLOBAL_SCOPE_KEY);
    expect(tagScopeKey(undefined)).toBe(GLOBAL_SCOPE_KEY);
    expect(tagScopeKey("   ")).toBe(GLOBAL_SCOPE_KEY);
    expect(tagScopeKey("space-1")).toBe("space-1");
  });

  it("applies Local-over-Global precedence in visibleTagsForSpace and findBestTagMatchForSpace", () => {
    const tags = [
      { id: "g-1", name: "Urgent", spaceId: null, normalizedKey: "urgent", scopeKey: "", createdAt: "2026-01-01T00:00:00Z" },
      { id: "g-2", name: "Ideas", spaceId: null, normalizedKey: "ideas", scopeKey: "", createdAt: "2026-01-02T00:00:00Z" },
      { id: "l-1", name: "URGENT", spaceId: "s-work", normalizedKey: "urgent", scopeKey: "s-work", createdAt: "2026-01-03T00:00:00Z" },
      { id: "l-2", name: "Recipe", spaceId: "s-food", normalizedKey: "recipe", scopeKey: "s-food", createdAt: "2026-01-04T00:00:00Z" },
    ];

    const workVisible = visibleTagsForSpace(tags, "s-work");
    expect(workVisible.map((t) => t.id)).toEqual(["l-1", "g-2"]);

    const foodVisible = visibleTagsForSpace(tags, "s-food");
    expect(foodVisible.map((t) => t.id)).toEqual(["l-2", "g-2", "g-1"]);

    expect(findBestTagMatchForSpace(tags, "urgent", "s-work")?.id).toBe("l-1");
    expect(findBestTagMatchForSpace(tags, "urgent", "s-food")?.id).toBe("g-1");
    expect(findBestTagMatchForSpace(tags, "recipe", "s-work")).toBeNull();
  });
});
