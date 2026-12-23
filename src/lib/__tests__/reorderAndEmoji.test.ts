import { describe, expect, it } from "vitest";
import { moveItemByDelta, reorderWithinPinnedGroup } from "@/lib/reorder";
import { isSingleGraphemeEmoji, sanitizeSpaceIcon } from "@/lib/security";

describe("single-grapheme emoji validation", () => {
  it("accepts single basic, skin-tone, and ZWJ emojis", () => {
    expect(isSingleGraphemeEmoji("📁")).toBe(true);
    expect(isSingleGraphemeEmoji("🚀")).toBe(true);
    expect(isSingleGraphemeEmoji("👩🏽‍💻")).toBe(true);
    expect(isSingleGraphemeEmoji("❤️")).toBe(true);
  });

  it("rejects empty text, plain ASCII letters/digits, and multi-emoji strings", () => {
    expect(isSingleGraphemeEmoji("")).toBe(false);
    expect(isSingleGraphemeEmoji("   ")).toBe(false);
    expect(isSingleGraphemeEmoji("A")).toBe(false);
    expect(isSingleGraphemeEmoji("12")).toBe(false);
    expect(isSingleGraphemeEmoji("📁🚀")).toBe(false);
    expect(isSingleGraphemeEmoji("🚀 hi")).toBe(false);
  });

  it("sanitizes space icon with safe fallback", () => {
    expect(sanitizeSpaceIcon(" 🧠 ")).toBe("🧠");
    expect(sanitizeSpaceIcon("not-an-emoji", "📁")).toBe("📁");
    expect(sanitizeSpaceIcon("🔥💧", "📁")).toBe("📁");
    expect(sanitizeSpaceIcon(null, "📁")).toBe("📁");
  });
});

describe("manual reorder helpers", () => {
  it("moves items by delta and respects bounds", () => {
    expect(moveItemByDelta(["a", "b", "c"], 1, -1)).toEqual(["b", "a", "c"]);
    expect(moveItemByDelta(["a", "b", "c"], 1, 1)).toEqual(["a", "c", "b"]);
    expect(moveItemByDelta(["a", "b", "c"], 0, -1)).toEqual(["a", "b", "c"]);
    expect(moveItemByDelta(["a", "b", "c"], 2, 1)).toEqual(["a", "b", "c"]);
  });

  it("keeps pinned and unpinned entries strictly isolated", () => {
    const entries = [
      { id: "p1", pinned: true },
      { id: "p2", pinned: true },
      { id: "u1", pinned: false },
      { id: "u2", pinned: false },
    ];

    // Cannot move last pinned item down into unpinned group
    expect(reorderWithinPinnedGroup(entries, "p2", 1)).toBeNull();
    // Cannot move first unpinned item up into pinned group
    expect(reorderWithinPinnedGroup(entries, "u1", -1)).toBeNull();

    // Moving within pinned group updates only pinned order
    const pinnedRes = reorderWithinPinnedGroup(entries, "p2", -1);
    expect(pinnedRes).not.toBeNull();
    expect(pinnedRes?.pinned).toBe(true);
    expect(pinnedRes?.groupIds).toEqual(["p2", "p1"]);
    expect(pinnedRes?.next.map((e) => e.id)).toEqual(["p2", "p1", "u1", "u2"]);

    // Moving within unpinned group updates only unpinned order
    const unpinnedRes = reorderWithinPinnedGroup(entries, "u1", 1);
    expect(unpinnedRes).not.toBeNull();
    expect(unpinnedRes?.pinned).toBe(false);
    expect(unpinnedRes?.groupIds).toEqual(["u2", "u1"]);
    expect(unpinnedRes?.next.map((e) => e.id)).toEqual(["p1", "p2", "u2", "u1"]);
  });
});
