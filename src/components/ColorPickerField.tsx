"use client";

import { useMemo, useRef, useState, type PointerEvent } from "react";
import { Check, Pipette } from "lucide-react";
import { sanitizeHexColor } from "@/lib/security";

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace("#", "");
  return [
    parseInt(clean.slice(0, 2), 16),
    parseInt(clean.slice(2, 4), 16),
    parseInt(clean.slice(4, 6), 16),
  ];
}

function rgbToHex(r: number, g: number, b: number): string {
  const toHex = (n: number) =>
    Math.max(0, Math.min(255, Math.round(n)))
      .toString(16)
      .padStart(2, "0");
  return `#${toHex(r)}${toHex(g)}${toHex(b)}`.toUpperCase();
}

function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  const rn = r / 255;
  const gn = g / 255;
  const bn = b / 255;
  const max = Math.max(rn, gn, bn);
  const min = Math.min(rn, gn, bn);
  const d = max - min;
  let h = 0;
  if (d !== 0) {
    if (max === rn) h = ((gn - bn) / d) % 6;
    else if (max === gn) h = (bn - rn) / d + 2;
    else h = (rn - gn) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  const s = max === 0 ? 0 : d / max;
  const v = max;
  return [h, s, v];
}

function hsvToRgb(h: number, s: number, v: number): [number, number, number] {
  const c = v * s;
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
  const m = v - c;
  let r = 0;
  let g = 0;
  let b = 0;
  if (h < 60) [r, g, b] = [c, x, 0];
  else if (h < 120) [r, g, b] = [x, c, 0];
  else if (h < 180) [r, g, b] = [0, c, x];
  else if (h < 240) [r, g, b] = [0, x, c];
  else if (h < 300) [r, g, b] = [x, 0, c];
  else [r, g, b] = [c, 0, x];
  return [
    Math.round((r + m) * 255),
    Math.round((g + m) * 255),
    Math.round((b + m) * 255),
  ];
}

function relativeLuminance(hex: string): number {
  const [r, g, b] = hexToRgb(hex).map((v) => {
    const s = v / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrastRatioOnWhite(hex: string): number {
  const lum = relativeLuminance(hex);
  return (1.0 + 0.05) / (lum + 0.05);
}

interface Props {
  value: string;
  swatches: readonly string[];
  onChange: (hex: string) => void;
  /** Optional deferred save callback: when provided, dragging only updates local preview until Apply or preset click. */
  onApply?: (hex: string) => void;
  applyLabel?: string;
  labelPrefix?: string;
  compact?: boolean;
  darkSurface?: boolean;
}

export default function ColorPickerField({
  value,
  swatches,
  onChange,
  onApply,
  applyLabel = "Apply",
  labelPrefix = "Color",
  compact = false,
  darkSurface = false,
}: Props) {
  const normalized = sanitizeHexColor(value, swatches[0] ?? "#6366f1").toUpperCase();
  const [pickerOpen, setPickerOpen] = useState(false);
  const [prevNormalized, setPrevNormalized] = useState(normalized);
  const [hexDraft, setHexDraft] = useState(normalized);
  const [hsv, setHsv] = useState<[number, number, number]>(() => {
    const [r, g, b] = hexToRgb(normalized);
    return rgbToHsv(r, g, b);
  });
  const svRef = useRef<HTMLDivElement>(null);
  const draggingSv = useRef(false);

  // Only resync HSV from an external prop change when the prop actually differs from what our current HSV produces.
  if (prevNormalized !== normalized) {
    setPrevNormalized(normalized);
    setHexDraft(normalized);
    const [cr, cg, cb] = hsvToRgb(hsv[0], hsv[1], hsv[2]);
    const currentProducedHex = rgbToHex(cr, cg, cb);
    if (currentProducedHex !== normalized) {
      const [r, g, b] = hexToRgb(normalized);
      setHsv(rgbToHsv(r, g, b));
    }
  }

  const activeHex = useMemo(() => {
    const [r, g, b] = hsvToRgb(hsv[0], hsv[1], hsv[2]);
    return rgbToHex(r, g, b);
  }, [hsv]);

  const applyHsv = (nextH: number, nextS: number, nextV: number) => {
    const clampedH = Math.max(0, Math.min(360, nextH));
    const clampedS = Math.max(0, Math.min(1, nextS));
    const clampedV = Math.max(0, Math.min(1, nextV));
    setHsv([clampedH, clampedS, clampedV]);
    const [r, g, b] = hsvToRgb(clampedH, clampedS, clampedV);
    const nextHex = rgbToHex(r, g, b);
    setHexDraft(nextHex);
    if (!onApply) {
      onChange(nextHex);
    }
  };

  const updateSvFromPointer = (e: PointerEvent<HTMLDivElement>) => {
    const rect = svRef.current?.getBoundingClientRect();
    if (!rect || rect.width === 0 || rect.height === 0) return;
    const s = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    const v = Math.max(0, Math.min(1, 1 - (e.clientY - rect.top) / rect.height));
    applyHsv(hsv[0], s, v);
  };

  const previewHex = onApply ? activeHex : normalized;
  const contrast = useMemo(() => contrastRatioOnWhite(previewHex), [previewHex]);
  const isCustomSelected = !swatches.some((c) => c.toUpperCase() === normalized);
  const swatchSize = compact ? "h-6 w-6 rounded-[7px]" : "h-8 w-8 rounded-[10px]";
  const hasUnappliedChange = Boolean(onApply && activeHex !== normalized);
  const customIconColor = relativeLuminance(previewHex) > 0.45 ? "#191918" : "#FFFFFF";

  return (
    <div className="flex flex-col gap-2.5">
      <div className="flex flex-wrap items-center gap-2">
        {swatches.map((c) => {
          const selected = c.toUpperCase() === normalized && !hasUnappliedChange;
          return (
            <button
              key={c}
              type="button"
              aria-label={`${labelPrefix} ${c}`}
              aria-pressed={selected}
              onClick={() => {
                const upper = c.toUpperCase();
                const [r, g, b] = hexToRgb(upper);
                setHsv(rgbToHsv(r, g, b));
                setHexDraft(upper);
                if (onApply) {
                  onApply(upper);
                } else {
                  onChange(upper);
                }
              }}
              className={`${swatchSize} transition ${
                selected
                  ? darkSurface
                    ? "ring-2 ring-white ring-offset-2 ring-offset-[#191918]"
                    : "ring-2 ring-neutral-600 ring-offset-2 dark:ring-white dark:ring-offset-neutral-900"
                  : "hover:scale-105"
              }`}
              style={{ background: c }}
            />
          );
        })}

        <button
          type="button"
          aria-label={`Custom ${labelPrefix.toLowerCase()} picker`}
          aria-expanded={pickerOpen}
          title="Custom color"
          onClick={() => setPickerOpen((open) => !open)}
          className={`${swatchSize} flex items-center justify-center border transition ${
            pickerOpen || isCustomSelected
              ? darkSurface
                ? "border-white/40 ring-2 ring-white ring-offset-2 ring-offset-[#191918]"
                : "border-neutral-400 ring-2 ring-neutral-600 ring-offset-2 dark:border-white/40 dark:ring-white dark:ring-offset-neutral-900"
              : darkSurface
                ? "border-white/20 bg-white/10 text-[#EAE9E4] hover:bg-white/15"
                : "border-black/15 bg-black/5 text-neutral-700 hover:bg-black/10 dark:border-white/20 dark:bg-white/10 dark:text-neutral-200 dark:hover:bg-white/15"
          }`}
          style={
            isCustomSelected || hasUnappliedChange
              ? { background: previewHex, color: customIconColor }
              : undefined
          }
        >
          <Pipette size={compact ? 12 : 14} />
        </button>
      </div>

      {pickerOpen && (
        <div
          className={`flex flex-col gap-2.5 rounded-xl border p-3 ${
            darkSurface
              ? "border-white/15 bg-[#191918]"
              : "border-black/10 bg-neutral-50 dark:border-white/10 dark:bg-neutral-800/80"
          }`}
        >
          {/* Saturation / Value gradient pad */}
          <div
            ref={svRef}
            role="slider"
            aria-label="Color saturation and brightness"
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={Math.round(hsv[1] * 100)}
            tabIndex={0}
            onKeyDown={(e) => {
              const step = e.shiftKey ? 0.1 : 0.05;
              if (e.key === "ArrowRight") {
                e.preventDefault();
                applyHsv(hsv[0], hsv[1] + step, hsv[2]);
              } else if (e.key === "ArrowLeft") {
                e.preventDefault();
                applyHsv(hsv[0], hsv[1] - step, hsv[2]);
              } else if (e.key === "ArrowUp") {
                e.preventDefault();
                applyHsv(hsv[0], hsv[1], hsv[2] + step);
              } else if (e.key === "ArrowDown") {
                e.preventDefault();
                applyHsv(hsv[0], hsv[1], hsv[2] - step);
              }
            }}
            onPointerDown={(e) => {
              draggingSv.current = true;
              e.currentTarget.setPointerCapture(e.pointerId);
              updateSvFromPointer(e);
            }}
            onPointerMove={(e) => {
              if (draggingSv.current) updateSvFromPointer(e);
            }}
            onPointerUp={(e) => {
              draggingSv.current = false;
              if (e.currentTarget.hasPointerCapture(e.pointerId)) {
                e.currentTarget.releasePointerCapture(e.pointerId);
              }
            }}
            className="relative h-28 w-full cursor-crosshair touch-none overflow-hidden rounded-lg border border-black/15 dark:border-white/15"
            style={{
              backgroundColor: `hsl(${Math.round(hsv[0])} 100% 50%)`,
              backgroundImage:
                "linear-gradient(to top, #000, transparent), linear-gradient(to right, #fff, transparent)",
            }}
          >
            <span
              className="pointer-events-none absolute h-4 w-4 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white shadow-[0_0_0_1.5px_rgba(0,0,0,0.65)]"
              style={{
                left: `${hsv[1] * 100}%`,
                top: `${(1 - hsv[2]) * 100}%`,
                backgroundColor: previewHex,
              }}
            />
          </div>

          {/* Hue slider */}
          <input
            type="range"
            min={0}
            max={360}
            value={Math.round(hsv[0])}
            aria-label="Color hue"
            onChange={(e) => applyHsv(Number(e.target.value), hsv[1], hsv[2])}
            className="h-3 w-full cursor-pointer touch-none appearance-none rounded-full"
            style={{
              background:
                "linear-gradient(to right, #ff0000, #ffff00, #00ff00, #00ffff, #0000ff, #ff00ff, #ff0000)",
            }}
          />

          {/* Hex input + contrast preview + optional Apply */}
          <div className="flex flex-wrap items-center gap-2">
            <span
              className="h-7 w-7 shrink-0 rounded-[8px] border border-black/15 dark:border-white/20"
              style={{ background: previewHex }}
              aria-hidden="true"
            />
            <input
              type="text"
              value={hexDraft}
              aria-label="Hex color code"
              maxLength={7}
              onChange={(e) => {
                const raw = e.target.value.toUpperCase();
                setHexDraft(raw);
                if (/^#[0-9A-F]{6}$/.test(raw)) {
                  const [r, g, b] = hexToRgb(raw);
                  setHsv(rgbToHsv(r, g, b));
                  if (!onApply) onChange(raw);
                }
              }}
              onBlur={() => setHexDraft(previewHex)}
              placeholder="#6366F1"
              className={`w-24 rounded-lg border px-2 py-1 font-mono text-xs outline-none ${
                darkSurface
                  ? "border-white/15 bg-white/5 text-white focus:border-[#A5B4FC]"
                  : "border-black/15 bg-white text-neutral-900 focus:border-[#4F46E5] dark:border-white/15 dark:bg-neutral-900 dark:text-white"
              }`}
            />
            <span
              className={`ml-auto text-[11px] font-medium ${
                darkSurface ? "text-[#9F9E96]" : "text-neutral-500 dark:text-neutral-400"
              }`}
              title="Contrast ratio against white text"
            >
              {contrast.toFixed(1)}:1 {contrast >= 4.5 ? "AA" : "Low"}
            </span>
            {onApply && (
              <button
                type="button"
                disabled={!hasUnappliedChange}
                onClick={() => onApply(activeHex)}
                className="inline-flex items-center gap-1 rounded-lg bg-[#4F46E5] px-2.5 py-1 text-xs font-semibold text-white transition hover:bg-[#4338CA] disabled:opacity-40"
              >
                <Check size={12} /> {applyLabel}
              </button>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
