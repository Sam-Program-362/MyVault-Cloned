"use client";

import { useMemo, useState } from "react";
import { Check, Globe, Folder, Plus, X } from "lucide-react";
import { useAppData } from "@/context/AppDataContext";
import { api } from "@/lib/api";
import { accessibleTagChipColors, CANONICAL_TAG_COLORS } from "@/lib/colorContrast";
import { normalizeDisplayName, normalizeTagKey, visibleTagsForSpace } from "@/lib/tagIdentity";
import type { Tag } from "@/lib/types";

interface Props {
  spaceId?: string;
  selected: Tag[];
  onChange: (tags: Tag[]) => void;
  onPendingChange: (pending: boolean) => void;
}

export default function TagPicker({ spaceId, selected, onChange, onPendingChange }: Props) {
  const { isDark, tags, refreshTags } = useAppData();
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [newColor, setNewColor] = useState<string>(CANONICAL_TAG_COLORS[0]);
  const [saveForFuture, setSaveForFuture] = useState(true);
  const [scope, setScope] = useState<"global" | "local">(spaceId ? "local" : "global");
  const [creating, setCreating] = useState(false);

  const scopedVisible = useMemo(() => visibleTagsForSpace(tags, spaceId), [tags, spaceId]);

  const suggestions = useMemo(() => {
    const selectedIds = new Set(selected.map((t) => t.id));
    const q = normalizeTagKey(query);
    return scopedVisible
      .filter((t) => !selectedIds.has(t.id))
      .filter((t) => (q ? normalizeTagKey(t.name).includes(q) : t.reusable))
      .slice(0, 8);
  }, [scopedVisible, query, selected]);

  const targetSpaceId = scope === "local" && spaceId ? spaceId : null;
  const queryKey = normalizeTagKey(query);
  const exactMatchInTargetScope =
    queryKey.length > 0 &&
    tags.some(
      (t) =>
        (t.spaceId ?? null) === targetSpaceId &&
        (t.normalizedKey || normalizeTagKey(t.name)) === queryKey,
    );

  const addExisting = (tag: Tag) => {
    onChange([...selected, tag]);
    setQuery("");
  };

  const removeTag = (id: string) => {
    onChange(selected.filter((t) => t.id !== id));
  };

  const createTag = async () => {
    const name = normalizeDisplayName(query);
    if (!name || creating) return;
    setCreating(true);
    onPendingChange(true);
    try {
      const created = await api.tags.create({
        name,
        color: newColor,
        textColor: "#ffffff",
        reusable: saveForFuture,
        spaceId: targetSpaceId,
      });
      onChange([...selected, created]);
      setQuery("");
      await refreshTags();
    } catch (error) {
      alert(error instanceof Error ? error.message : "Couldn’t create the tag.");
    } finally {
      setCreating(false);
      onPendingChange(false);
    }
  };

  return (
    <div className="relative" aria-busy={creating} inert={creating}>
      <div className="tag-picker-row">
        {selected.map((tag) => {
          const chip = accessibleTagChipColors(tag.color, isDark, false);
          return (
            <span
              key={tag.id}
              className="flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs font-medium"
              style={{ background: chip.container, color: chip.content, borderColor: chip.border }}
            >
              {tag.name}
              <button
                type="button"
                onClick={() => removeTag(tag.id)}
                aria-label={`Remove ${tag.name} tag`}
                className="opacity-80 hover:opacity-100"
              >
                <X size={11} />
              </button>
            </span>
          );
        })}
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          onFocus={() => setOpen(true)}
          onKeyDown={(e) => {
            if (e.key === "Enter" && query.trim() && !exactMatchInTargetScope) {
              e.preventDefault();
              void createTag();
            }
          }}
          placeholder="Add tag…"
          aria-label="Add tag"
          className="tag-picker-input"
        />
      </div>

      {open && (query.trim() || suggestions.length > 0) && (
        <div className="tag-picker-menu ui-radius absolute z-20 mt-2 w-72 border border-black/10 bg-white p-3 shadow-xl dark:border-white/10 dark:bg-neutral-800">
          <div className="flex items-center justify-between">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-neutral-400">Tags</p>
            <button type="button" onClick={() => setOpen(false)} aria-label="Close tags" className="text-neutral-400 hover:text-neutral-600">
              <X size={13} />
            </button>
          </div>

          <div className="mt-2 flex max-h-40 flex-col gap-1 overflow-y-auto">
            {suggestions.map((tag) => (
              <button
                key={tag.id}
                type="button"
                onClick={() => addExisting(tag)}
                className="flex items-center gap-2 rounded-lg px-2 py-1.5 text-left text-sm hover:bg-black/5 dark:hover:bg-white/10"
              >
                <span className="h-2.5 w-2.5 shrink-0 rounded-full" style={{ background: tag.color }} />
                <span className="truncate text-neutral-700 dark:text-neutral-200">{tag.name}</span>
                <span className="ml-auto shrink-0 rounded bg-black/5 px-1.5 py-0.5 text-[10px] font-medium text-neutral-500 dark:bg-white/10 dark:text-neutral-300">
                  {tag.spaceId ? "Local" : "Global"}
                </span>
              </button>
            ))}
            {suggestions.length === 0 && (
              <p className="px-2 py-1 text-xs text-neutral-400">No matching tags yet.</p>
            )}
          </div>

          {query.trim() && !exactMatchInTargetScope && (
            <div className="mt-3 border-t border-black/10 pt-3 dark:border-white/10">
              <p className="mb-1.5 text-xs text-neutral-500 dark:text-neutral-400">
                Create new tag “{query.trim()}”
              </p>
              {spaceId && (
                <div className="mb-2 flex gap-1.5">
                  <button
                    type="button"
                    onClick={() => setScope("local")}
                    className={`flex flex-1 items-center justify-center gap-1 rounded-lg border px-2 py-1 text-[11px] font-medium ${
                      scope === "local"
                        ? "border-transparent bg-[#4F46E5] text-white"
                        : "border-black/10 text-neutral-500 dark:border-white/10 dark:text-neutral-300"
                    }`}
                  >
                    <Folder size={11} /> This space
                  </button>
                  <button
                    type="button"
                    onClick={() => setScope("global")}
                    className={`flex flex-1 items-center justify-center gap-1 rounded-lg border px-2 py-1 text-[11px] font-medium ${
                      scope === "global"
                        ? "border-transparent bg-[#4F46E5] text-white"
                        : "border-black/10 text-neutral-500 dark:border-white/10 dark:text-neutral-300"
                    }`}
                  >
                    <Globe size={11} /> Global
                  </button>
                </div>
              )}
              <div className="flex flex-wrap gap-1.5">
                {CANONICAL_TAG_COLORS.map((c) => (
                  <button
                    key={c}
                    type="button"
                    aria-label={`Tag color ${c}`}
                    aria-pressed={newColor === c}
                    onClick={() => setNewColor(c)}
                    className={`h-5 w-5 rounded-full ${newColor === c ? "ring-2 ring-neutral-500 ring-offset-1" : ""}`}
                    style={{ background: c }}
                  />
                ))}
              </div>
              <label className="mt-2 flex items-center gap-2 text-xs text-neutral-600 dark:text-neutral-300">
                <button
                  type="button"
                  aria-label="Save this tag for future entries"
                  aria-pressed={saveForFuture}
                  onClick={() => setSaveForFuture((v) => !v)}
                  className={`flex h-4 w-4 items-center justify-center rounded border ${
                    saveForFuture ? "border-transparent bg-[#4F46E5] text-white" : "border-neutral-400"
                  }`}
                >
                  {saveForFuture && <Check size={11} />}
                </button>
                Save this tag (color &amp; style) for future entries
              </label>
              <button
                type="button"
                onClick={() => void createTag()}
                className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-lg bg-[#4F46E5] py-1.5 text-xs font-semibold text-white hover:bg-[#4338CA]"
              >
                <Plus size={13} /> Create &amp; add tag
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
