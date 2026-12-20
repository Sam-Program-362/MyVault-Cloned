export interface TagChipColors {
  container: string;
  content: string;
  border: string;
}

export interface SpaceChipColors {
  bg: string;
  fg: string;
  countFg: string;
}

type RGB = [number, number, number];

export const CANONICAL_TAG_COLORS = [
  "#4F46E5",
  "#DB2777",
  "#B45309",
  "#047857",
  "#0E7490",
  "#7C3AED",
  "#DC2626",
  "#0369A1",
] as const;

export const CANONICAL_SPACE_COLORS = [
  "#6366F1",
  "#EC4899",
  "#F59E0B",
  "#10B981",
  "#06B6D4",
  "#8B5CF6",
  "#EF4444",
  "#0EA5E9",
] as const;

export function parseHex(hex: string, fallback = "#4F46E5"): RGB {
  const trimmed = (hex || "").trim();
  const valid = /^#?[0-9a-f]{6}$/i.test(trimmed)
    ? trimmed.replace("#", "")
    : fallback.replace("#", "");
  return [
    parseInt(valid.slice(0, 2), 16),
    parseInt(valid.slice(2, 4), 16),
    parseInt(valid.slice(4, 6), 16),
  ];
}

function toHex([r, g, b]: RGB): string {
  const clamp = (n: number) =>
    Math.max(0, Math.min(255, Math.round(n)))
      .toString(16)
      .padStart(2, "0");
  return `#${clamp(r)}${clamp(g)}${clamp(b)}`.toUpperCase();
}

function toRgba([r, g, b]: RGB, alpha: number): string {
  return `rgba(${Math.round(r)}, ${Math.round(g)}, ${Math.round(b)}, ${alpha})`;
}

function lerpRgb(a: RGB, b: RGB, t: number): RGB {
  return [
    a[0] + (b[0] - a[0]) * t,
    a[1] + (b[1] - a[1]) * t,
    a[2] + (b[2] - a[2]) * t,
  ];
}

export function relativeLuminance([r, g, b]: RGB): number {
  const channel = (v: number) => {
    const s = v / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  };
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
}

export function contrastRatio(a: RGB, b: RGB): number {
  const la = relativeLuminance(a);
  const lb = relativeLuminance(b);
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
}

export function accessibleSpaceChipColors(rawHex: string): SpaceChipColors {
  const raw = parseHex(rawHex);
  const slate900: RGB = [15, 23, 42];
  const darkInk: RGB = [23, 23, 23];
  const white: RGB = [255, 255, 255];
  let fill = raw;
  let fgRgb: RGB =
    contrastRatio(fill, darkInk) >= contrastRatio(fill, white) ? darkInk : white;
  let t = 0;
  while (contrastRatio(fill, fgRgb) < 4.6 && t < 0.7) {
    t = Math.min(0.7, t + 0.08);
    fill = lerpRgb(raw, slate900, t);
    fgRgb = white;
  }
  return {
    bg: toHex(fill),
    fg: toHex(fgRgb),
    countFg: toRgba(fgRgb, 0.94),
  };
}

export function accessibleTagChipColors(
  baseHex: string,
  dark: boolean,
  selected: boolean,
  minRatio = 7.0,
): TagChipColors {
  const base = parseHex(baseHex);
  const white: RGB = [255, 255, 255];
  const slate900: RGB = [15, 23, 42];
  const darkBase: RGB = [26, 26, 30];

  if (selected) {
    let fill =
      relativeLuminance(base) >= 0.18 && relativeLuminance(base) <= 0.45
        ? lerpRgb(base, slate900, 0.42)
        : base;
    const whiteContrast = contrastRatio(fill, white);
    const darkContrast = contrastRatio(fill, slate900);
    const fg = darkContrast > whiteContrast ? slate900 : white;
    if (Math.max(whiteContrast, darkContrast) < 4.5) {
      fill = lerpRgb(base, slate900, 0.55);
      return {
        container: toHex(fill),
        content: "#FFFFFF",
        border: "transparent",
      };
    }
    return {
      container: toHex(fill),
      content: toHex(fg),
      border: "transparent",
    };
  }

  if (dark) {
    const container = lerpRgb(darkBase, base, 0.26);
    let t = 0.74;
    let content = lerpRgb(base, white, t);
    while (contrastRatio(container, content) < minRatio && t < 1) {
      t = Math.min(1, t + 0.04);
      content = lerpRgb(base, white, t);
    }
    const border = lerpRgb(base, white, 0.45);
    return {
      container: toHex(container),
      content: toHex(content),
      border: toRgba(border, 0.28),
    };
  }

  const container = lerpRgb(white, base, 0.12);
  let t = relativeLuminance(base) > 0.35 ? 0.62 : 0.35;
  let content = lerpRgb(base, slate900, t);
  while (contrastRatio(container, content) < minRatio && t < 1) {
    t = Math.min(1, t + 0.05);
    content = lerpRgb(base, slate900, t);
  }
  return {
    container: toHex(container),
    content: toHex(content),
    border: toRgba(base, 0.24),
  };
}
