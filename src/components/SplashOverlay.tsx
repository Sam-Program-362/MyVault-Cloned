"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import {
  ArrowDown,
  ArrowUp,
  ArrowUpDown,
  Check,
  MoreHorizontal,
  Pencil,
  Plus,
  Settings as SettingsIcon,
  Sparkles,
  Trash2,
} from "lucide-react";
import { useAppData } from "@/context/AppDataContext";
import { CANONICAL_SPACE_COLORS } from "@/lib/colorContrast";
import { moveItemByDelta } from "@/lib/reorder";
import { isSingleGraphemeEmoji } from "@/lib/security";
import type { Space } from "@/lib/types";
import ColorPickerField from "@/components/ColorPickerField";
import Wallpaper from "@/components/Wallpaper";
import SettingsPanel from "@/components/SettingsPanel";

const ICON_CHOICES = ["📁", "📝", "💡", "🧠", "🎨", "🛠️", "📚", "🎮", "🍳", "💼", "🌱", "🔒"];

function AnimatedTitle({ text }: { text: string }) {
  const letters = useMemo(() => text.split(""), [text]);
  return (
    <h1 className="text-[clamp(2.2rem,8vw,4.2rem)] font-black tracking-tight text-[#EAE9E4] drop-shadow-[0_6px_30px_rgba(0,0,0,0.45)]">
      {letters.map((letter, i) => (
        <span
          key={`${letter}-${i}`}
          className="splash-letter"
          style={{ animationDelay: `${i * 0.045}s` }}
        >
          {letter === " " ? "\u00A0" : letter}
        </span>
      ))}
    </h1>
  );
}

export default function SplashOverlay() {
  const {
    settings,
    spaces,
    addSpace,
    renameSpace,
    deleteSpace,
    reorderSpaces,
    setEntered,
    setCurrentSpaceId,
  } = useAppData();
  const [creating, setCreating] = useState(false);
  const [editingSpace, setEditingSpace] = useState<Space | null>(null);
  const [menuOpenId, setMenuOpenId] = useState<string | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [reordering, setReordering] = useState(false);
  const [name, setName] = useState("");
  const [icon, setIcon] = useState(ICON_CHOICES[0]);
  const [customEmoji, setCustomEmoji] = useState("");
  const [color, setColor] = useState<string>(CANONICAL_SPACE_COLORS[0]);
  const [busy, setBusy] = useState(false);
  const [entranceDone, setEntranceDone] = useState(false);
  const [movingSpace, setMovingSpace] = useState(false);
  const saveAttemptRef = useRef(0);

  useEffect(() => {
    const timer = setTimeout(() => setEntranceDone(true), 950);
    return () => clearTimeout(timer);
  }, []);

  if (!settings) return null;

  const enter = (spaceId: string) => {
    setCurrentSpaceId(spaceId);
    setEntered(true);
  };

  const openCreate = () => {
    setReordering(false);
    setEditingSpace(null);
    setName("");
    setIcon(ICON_CHOICES[0]);
    setCustomEmoji("");
    setColor(CANONICAL_SPACE_COLORS[0]);
    setCreating(true);
    setMenuOpenId(null);
  };

  const openEdit = (space: Space) => {
    setReordering(false);
    setCreating(false);
    setEditingSpace(space);
    setName(space.name);
    const spaceIcon = space.icon || ICON_CHOICES[0];
    setIcon(spaceIcon);
    setCustomEmoji(ICON_CHOICES.includes(spaceIcon) ? "" : spaceIcon);
    setColor(space.color || CANONICAL_SPACE_COLORS[0]);
    setMenuOpenId(null);
  };

  const closeForm = () => {
    saveAttemptRef.current += 1;
    setBusy(false);
    setCreating(false);
    setEditingSpace(null);
    setName("");
    setCustomEmoji("");
  };

  const handleSave = async () => {
    if (!name.trim() || busy) return;
    const attempt = ++saveAttemptRef.current;
    setBusy(true);
    try {
      if (editingSpace) {
        await renameSpace(editingSpace.id, { name: name.trim(), icon, color });
        if (saveAttemptRef.current === attempt) closeForm();
      } else {
        const space = await addSpace({ name: name.trim(), icon, color });
        if (saveAttemptRef.current === attempt) {
          closeForm();
          enter(space.id);
        }
      }
    } finally {
      if (saveAttemptRef.current === attempt) setBusy(false);
    }
  };

  const handleDelete = async (space: Space) => {
    setMenuOpenId(null);
    if (!confirm(`Delete “${space.name}” and all of its entries? This cannot be undone.`)) return;
    await deleteSpace(space.id);
  };

  const handleMoveSpace = async (index: number, delta: -1 | 1) => {
    if (movingSpace) return;
    const next = moveItemByDelta(spaces, index, delta);
    if (next === spaces) return;
    setMovingSpace(true);
    try {
      await reorderSpaces(next.map((s) => s.id));
    } finally {
      setMovingSpace(false);
    }
  };

  const showForm = creating || editingSpace !== null;

  return (
    <div className="fixed inset-0 z-50 flex flex-col items-center overflow-y-auto bg-[#191918] text-[#EAE9E4]">
      <Wallpaper splash />

      {/* Top-right Reorder + Settings actions */}
      <div
        className="relative z-20 flex w-full max-w-4xl items-center justify-end gap-2 px-6"
        style={{
          paddingTop: "max(1.25rem, env(safe-area-inset-top))",
          paddingRight: "max(1.5rem, env(safe-area-inset-right))",
        }}
      >
        {spaces.length > 1 && (
          <button
            type="button"
            onClick={() => {
              setReordering((v) => !v);
              setMenuOpenId(null);
            }}
            aria-pressed={reordering}
            aria-label={reordering ? "Done reordering spaces" : "Reorder spaces"}
            title={reordering ? "Done reordering" : "Reorder spaces"}
            className={`flex h-10 items-center gap-1.5 rounded-xl border px-3 text-xs font-semibold backdrop-blur transition ${
              reordering
                ? "border-[#A5B4FC] bg-[#4F46E5] text-white"
                : "border-white/10 bg-[#202020]/80 text-[#EAE9E4]/80 hover:border-white/25 hover:bg-[#2A2A28] hover:text-white"
            }`}
          >
            {reordering ? <Check size={15} /> : <ArrowUpDown size={15} />}
            <span>{reordering ? "Done" : "Reorder"}</span>
          </button>
        )}
        <button
          type="button"
          onClick={() => setSettingsOpen(true)}
          aria-label="Settings"
          title="Settings"
          className="flex h-10 w-10 items-center justify-center rounded-xl border border-white/10 bg-[#202020]/80 text-[#EAE9E4]/80 backdrop-blur transition hover:border-white/25 hover:bg-[#2A2A28] hover:text-white"
        >
          <SettingsIcon size={18} />
        </button>
      </div>

      <div
        className="relative z-10 flex w-full flex-1 flex-col items-center px-6 pt-6"
        style={{
          paddingBottom: "max(3.5rem, env(safe-area-inset-bottom))",
          paddingLeft: "max(1.5rem, env(safe-area-inset-left))",
          paddingRight: "max(1.5rem, env(safe-area-inset-right))",
        }}
      >
        <div className="flex flex-1 flex-col items-center justify-center text-center">
          {/* Unboxed tracked eyebrow */}
          <div className="fade-up mb-3 flex items-center gap-2 text-[11px] font-semibold uppercase tracking-[0.24em] text-[#A5B4FC]">
            <Sparkles size={13} className="glow-pulse text-[#A5B4FC]" />
            <span>Your organized vault</span>
          </div>
          <AnimatedTitle text={settings.appName || "MyVault"} />
          <p className="fade-up mt-4 max-w-md text-balance text-sm text-[#9F9E96]" style={{ animationDelay: "0.3s" }}>
            {reordering
              ? "Use the arrow buttons on each space card to set your preferred order."
              : "Pick a space to jump into, or create a new one. Everything you write stays neatly organized, searchable, and yours."}
          </p>
        </div>

        <div className="mt-10 w-full max-w-3xl pb-10">
          <div className="fade-up grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4" style={{ animationDelay: "0.4s" }}>
            {spaces.map((space, i) => {
              const animateEntrance = !entranceDone && !reordering;
              return (
              <div
                key={space.id}
                className={`${animateEntrance ? "pop-in " : ""}group relative flex flex-col rounded-2xl border bg-[#202020]/85 backdrop-blur transition ${
                  reordering
                    ? "border-[#A5B4FC]/45"
                    : "border-white/10 hover:-translate-y-0.5 hover:border-white/25 hover:bg-[#262624]"
                }`}
                style={animateEntrance ? { animationDelay: `${0.45 + Math.min(i, 6) * 0.05}s` } : undefined}
              >
                <button
                  type="button"
                  disabled={reordering}
                  onClick={() => enter(space.id)}
                  className="flex flex-1 flex-col items-start gap-2.5 p-4 text-left disabled:cursor-default"
                >
                  <span
                    className="flex h-10 w-10 items-center justify-center rounded-xl text-xl"
                    style={{ background: `${space.color}2E` }}
                  >
                    {space.icon}
                  </span>
                  <span className="line-clamp-1 pr-6 font-semibold text-[#EAE9E4]">{space.name}</span>
                  <span className="text-xs text-[#9F9E96]">
                    {space.entryCount ?? 0} {(space.entryCount ?? 0) === 1 ? "entry" : "entries"}
                  </span>
                </button>

                {reordering ? (
                  <div className="flex items-center justify-end gap-1 border-t border-white/10 px-2.5 py-1.5">
                    <button
                      type="button"
                      disabled={i === 0}
                      onClick={() => void handleMoveSpace(i, -1)}
                      aria-label={`Move ${space.name} earlier`}
                      className="flex h-9 w-9 items-center justify-center rounded-lg border border-white/10 bg-white/5 text-[#EAE9E4] hover:bg-white/15 disabled:opacity-30"
                    >
                      <ArrowUp size={15} />
                    </button>
                    <button
                      type="button"
                      disabled={i === spaces.length - 1}
                      onClick={() => void handleMoveSpace(i, 1)}
                      aria-label={`Move ${space.name} later`}
                      className="flex h-9 w-9 items-center justify-center rounded-lg border border-white/10 bg-white/5 text-[#EAE9E4] hover:bg-white/15 disabled:opacity-30"
                    >
                      <ArrowDown size={15} />
                    </button>
                  </div>
                ) : (
                  <>
                    {/* Per-card ⋯ menu button */}
                    <button
                      type="button"
                      aria-label={`Manage ${space.name} space`}
                      onClick={(e) => {
                        e.stopPropagation();
                        setMenuOpenId((prev) => (prev === space.id ? null : space.id));
                      }}
                      className="absolute right-2.5 top-2.5 flex h-7 w-7 items-center justify-center rounded-lg text-[#9F9E96] transition hover:bg-white/10 hover:text-white"
                    >
                      <MoreHorizontal size={15} />
                    </button>

                    {menuOpenId === space.id && (
                      <div className="absolute right-2.5 top-10 z-30 w-36 rounded-xl border border-white/15 bg-[#242422] p-1 shadow-xl">
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            openEdit(space);
                          }}
                          className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs font-medium text-[#EAE9E4] hover:bg-white/10"
                        >
                          <Pencil size={12} /> Edit space
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            void handleDelete(space);
                          }}
                          className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs font-medium text-[#FCA5A5] hover:bg-red-500/15"
                        >
                          <Trash2 size={12} /> Delete
                        </button>
                      </div>
                    )}
                  </>
                )}
              </div>
              );
            })}

            {!showForm && !reordering && (
              <button
                type="button"
                onClick={openCreate}
                className="pop-in flex min-h-[124px] flex-col items-center justify-center gap-2 rounded-2xl border border-dashed border-white/25 text-[#9F9E96] transition hover:border-[#A5B4FC]/70 hover:text-[#EAE9E4]"
                style={{ animationDelay: `${0.45 + Math.min(spaces.length, 6) * 0.05}s` }}
              >
                <Plus size={20} />
                <span className="text-sm font-medium">New space</span>
              </button>
            )}
          </div>

          {showForm && (
            <div className="pop-in mt-4 rounded-2xl border border-white/15 bg-[#202020]/95 p-4 backdrop-blur">
              <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-[#9F9E96]">
                {editingSpace ? `Edit “${editingSpace.name}”` : "Create a new space"}
              </p>
              <input
                autoFocus
                value={name}
                onChange={(e) => setName(e.target.value)}
                onKeyDown={(e) => e.key === "Enter" && void handleSave()}
                placeholder="Space name, e.g. Work notes"
                className="w-full rounded-xl border border-white/15 bg-[#191918] px-4 py-2.5 text-sm text-[#EAE9E4] placeholder:text-[#74736D] outline-none focus:border-[#4F46E5]"
              />
              <div className="mt-3 flex flex-wrap items-center gap-2">
                {ICON_CHOICES.map((ic) => (
                  <button
                    key={ic}
                    type="button"
                    onClick={() => {
                      setIcon(ic);
                      setCustomEmoji("");
                    }}
                    className={`flex h-8 w-8 items-center justify-center rounded-lg text-base ${icon === ic ? "bg-[#4F46E5]/30 ring-2 ring-[#A5B4FC]" : "bg-white/5 hover:bg-white/10"}`}
                  >
                    {ic}
                  </button>
                ))}
                <input
                  value={customEmoji}
                  aria-label="Custom single emoji icon"
                  placeholder="✨"
                  onChange={(e) => {
                    const raw = e.target.value;
                    setCustomEmoji(raw);
                    if (isSingleGraphemeEmoji(raw)) {
                      setIcon(raw.trim());
                    }
                  }}
                  className={`h-8 w-14 rounded-lg border bg-[#191918] text-center text-base outline-none ${
                    customEmoji && !isSingleGraphemeEmoji(customEmoji)
                      ? "border-red-400 text-red-300"
                      : !ICON_CHOICES.includes(icon)
                        ? "border-[#A5B4FC] ring-2 ring-[#A5B4FC]/60"
                        : "border-white/15 text-[#EAE9E4]"
                  }`}
                  title="Type any single emoji"
                />
              </div>
              {customEmoji && !isSingleGraphemeEmoji(customEmoji) && (
                <p className="mt-1 text-[11px] text-red-300">Enter a single emoji icon.</p>
              )}
              <div className="mt-3">
                <ColorPickerField
                  value={color}
                  swatches={CANONICAL_SPACE_COLORS}
                  onChange={setColor}
                  labelPrefix="Space color"
                  darkSurface
                />
              </div>
              <div className="mt-4 flex justify-end gap-2">
                <button
                  type="button"
                  onClick={closeForm}
                  className="rounded-xl px-3 py-2 text-sm text-[#9F9E96] hover:text-white"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  onClick={() => void handleSave()}
                  disabled={!name.trim() || busy}
                  className="rounded-xl bg-[#4F46E5] px-4 py-2 text-sm font-semibold text-white transition hover:bg-[#4338CA] disabled:opacity-50"
                >
                  {busy ? "Saving…" : editingSpace ? "Save changes" : "Create & enter"}
                </button>
              </div>
            </div>
          )}
        </div>
      </div>

      {settingsOpen && <SettingsPanel onClose={() => setSettingsOpen(false)} />}
    </div>
  );
}
