import { describe, expect, it } from "vitest";
import {
  accessibleSpaceChipColors,
  accessibleTagChipColors,
  CANONICAL_SPACE_COLORS,
  CANONICAL_TAG_COLORS,
  contrastRatio,
  parseHex,
} from "../colorContrast";

describe("accessibleTagChipColors (WCAG AAA parity with Android v1.1.0)", () => {
  const testHexes = [
    ...CANONICAL_TAG_COLORS,
    "#FACC15",
    "#22D3EE",
    "#22C55E",
    "#F59E0B",
    "#38BDF8",
    "#FFFFFF",
    "#000000",
  ];

  it("achieves >= 7.0:1 WCAG AAA contrast for all unselected Dark mode tags", () => {
    for (const hex of testHexes) {
      const chip = accessibleTagChipColors(hex, true, false);
      const ratio = contrastRatio(parseHex(chip.container), parseHex(chip.content));
      expect(ratio, `Dark unselected ${hex} -> ${chip.content} on ${chip.container}`).toBeGreaterThanOrEqual(7.0);
    }
  });

  it("achieves >= 7.0:1 WCAG AAA contrast for all unselected Light mode tags", () => {
    for (const hex of testHexes) {
      const chip = accessibleTagChipColors(hex, false, false);
      const ratio = contrastRatio(parseHex(chip.container), parseHex(chip.content));
      expect(ratio, `Light unselected ${hex} -> ${chip.content} on ${chip.container}`).toBeGreaterThanOrEqual(7.0);
    }
  });

  it("achieves >= 4.5:1 WCAG AA contrast for all selected tags including bright hues", () => {
    for (const hex of testHexes) {
      const chip = accessibleTagChipColors(hex, true, true);
      const ratio = contrastRatio(parseHex(chip.container), parseHex(chip.content));
      expect(ratio, `Selected ${hex} -> ${chip.content} on ${chip.container}`).toBeGreaterThanOrEqual(4.5);
    }
  });

  it("achieves >= 4.5:1 contrast for all canonical Space navigation pills", () => {
    for (const hex of CANONICAL_SPACE_COLORS) {
      const chip = accessibleSpaceChipColors(hex);
      const ratio = contrastRatio(parseHex(chip.bg), parseHex(chip.fg));
      expect(ratio, `Space chip ${hex} -> ${chip.fg} on ${chip.bg}`).toBeGreaterThanOrEqual(4.5);
    }
  });
});
