"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  ArrowUpDown,
  ChevronDown,
  ChevronUp,
  LayoutGrid,
  List,
  Pin,
  Plus,
  Search,
  Settings as SettingsIcon,
  Sparkles,
  Tag as TagIcon,
  Trash2,
  X,
} from "lucide-react";
import { useAppData } from "@/context/AppDataContext";
import { api } from "@/lib/api";
import { accessibleSpaceChipColors, accessibleTagChipColors } from "@/lib/colorContrast";
import { reorderWithinPinnedGroup } from "@/lib/reorder";
import { sanitizeSafeUrl } from "@/lib/security";
import { visibleTagsForSpace } from "@/lib/tagIdentity";
import type { Entry } from "@/lib/types";
import Wallpaper from "@/components/Wallpaper";
import SplashOverlay from "@/components/SplashOverlay";
import EntryEditor from "@/components/EntryEditor";
import SettingsPanel from "@/components/SettingsPanel";

function timeAgo(dateStr: string) {
  const diff = Date.now() - new Date(dateStr).getTime();
  const mins = Math.floor(diff / 60000);
  if (mins < 1) return "just now";
  if (mins < 60) return `${mins}m ago`;
  const hrs = Math.floor(mins / 60);
  if (hrs < 24) return `${hrs}h ago`;
  const days = Math.floor(hrs / 24);
  if (days < 30) return `${days}d ago`;
  return new Date(dateStr).toLocaleDateString();
}

function plainTextPreview(markdown: string) {
  return markdown
    .replace(/!\[.*?\]\(.*?\)/g, "")
    .replace(/\[(.*?)\]\(.*?\)/g, "$1")
    .replace(/[#>*_`~-]/g, "")
    .trim();
}

export default function AppShell() {
  const {
    loading,
    isDark,
    settings,
    spaces,
    tags,
    entered,
    currentSpaceId,
    setEntered,
    setCurrentSpaceId,
    addSpace,
    renameSpace,
    deleteSpace,
    pendingOpenEntry,
    clearPendingOpenEntry,
  } = useAppData();

  const [entries, setEntries] = useState<Entry[]>([]);
  const [entriesLoading, setEntriesLoading] = useState(true);
  const entriesRequest = useRef(0);
  const entriesCacheRef = useRef<Map<string, Entry[]>>(new Map());
  const savedScrollYRef = useRef(0);
  const [search, setSearch] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [searchAllSpaces, setSearchAllSpaces] = useState(false);

  useEffect(() => {
    const trimmed = search.trim();
    const timer = setTimeout(() => setDebouncedSearch(trimmed), trimmed ? 200 : 0);
    return () => clearTimeout(timer);
  }, [search]);
  const [tagFilter, setTagFilter] = useState<string | null>(null);
  const [viewMode, setViewMode] = useState<"cards" | "list">("cards");
  const [reorderMode, setReorderMode] = useState(false);
  const [reordering, setReordering] = useState(false);
  const [expandedListIds, setExpandedListIds] = useState<Record<string, boolean>>({});
  const [selectedEntryId, setSelectedEntryId] = useState<string | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [spaceMenuOpen, setSpaceMenuOpen] = useState<string | null>(null);
  const [editingSpace, setEditingSpace] = useState<{ id: string; name: string } | null>(null);
  const [addingSpace, setAddingSpace] = useState(false);
  const [newSpaceName, setNewSpaceName] = useState("");

  const currentSpace = spaces.find((s) => s.id === currentSpaceId) ?? null;

  const scopedFilterTags = useMemo(
    () =>
      visibleTagsForSpace(tags, searchAllSpaces ? null : currentSpaceId).filter(
        (t) => t.reusable,
      ),
    [tags, searchAllSpaces, currentSpaceId],
  );

  const canReorderEntries =
    !searchAllSpaces &&
    Boolean(currentSpaceId) &&
    !search.trim() &&
    !tagFilter &&
    entries.length > 1;

  const activeReorderMode = reorderMode && canReorderEntries;

  const entriesCacheKey = `${searchAllSpaces ? "all" : currentSpaceId ?? "none"}::${tagFilter ?? ""}::${debouncedSearch}`;

  const openEntry = useCallback((entryId: string) => {
    savedScrollYRef.current = typeof window !== "undefined" ? window.scrollY : 0;
    setSelectedEntryId(entryId);
  }, []);

  const closeEntry = useCallback(() => {
    setSelectedEntryId(null);
    if (typeof window !== "undefined") {
      requestAnimationFrame(() => window.scrollTo(0, savedScrollYRef.current));
    }
  }, []);

  const loadEntries = useCallback(async (options?: { background?: boolean }) => {
    const request = ++entriesRequest.current;
    const cacheKey = entriesCacheKey;
    const cached = entriesCacheRef.current.get(cacheKey);
    // Defer state transitions so effect-triggered and manual refreshes share one path.
    await Promise.resolve();
    if (request !== entriesRequest.current) return;
    if (cached) {
      setEntries(cached);
      setEntriesLoading(false);
    } else if (!options?.background) {
      setEntriesLoading(true);
    }
    try {
      const data = await api.entries.list({
        spaceId: searchAllSpaces ? undefined : currentSpaceId ?? undefined,
        q: debouncedSearch || undefined,
        tagId: tagFilter ?? undefined,
      });
      entriesCacheRef.current.set(cacheKey, data);
      if (request === entriesRequest.current) setEntries(data);
    } finally {
      if (request === entriesRequest.current) setEntriesLoading(false);
    }
  }, [currentSpaceId, debouncedSearch, entriesCacheKey, searchAllSpaces, tagFilter]);

  useEffect(() => {
    if (!entered) return;
    void loadEntries();
    return () => {
      entriesRequest.current += 1;
    };
  }, [entered, loadEntries]);

  useEffect(() => {
    if (!pendingOpenEntry) return;
    let active = true;
    void Promise.resolve().then(() => {
      if (!active) return;
      setSettingsOpen(false);
      setSearchAllSpaces(false);
      setReorderMode(false);
      setSelectedEntryId(pendingOpenEntry.entryId);
      clearPendingOpenEntry();
    });
    return () => {
      active = false;
    };
  }, [pendingOpenEntry, clearPendingOpenEntry]);

  if (loading || !settings) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#191918] text-[#9F9E96]">
        <Sparkles className="glow-pulse mr-2 text-[#A5B4FC]" size={18} /> Loading your vault…
      </div>
    );
  }

  if (!entered) {
    return <SplashOverlay />;
  }

  const handleSelectSpace = (spaceId: string) => {
    setCurrentSpaceId(spaceId);
    setSearchAllSpaces(false);
    setReorderMode(false);
    const nextVisible = visibleTagsForSpace(tags, spaceId);
    if (tagFilter && !nextVisible.some((t) => t.id === tagFilter)) {
      setTagFilter(null);
    }
  };

  const handleCreateEntry = async () => {
    if (!currentSpaceId) return;
    setReorderMode(false);
    const created = await api.entries.create({ spaceId: currentSpaceId, title: "Untitled entry" });
    entriesRequest.current += 1;
    setEntriesLoading(false);
    setEntries((prev) => {
      const next = [created, ...prev.filter((entry) => entry.id !== created.id)];
      entriesCacheRef.current.set(entriesCacheKey, next);
      return next;
    });
    openEntry(created.id);
  };

  const handleCreateSpace = async () => {
    if (!newSpaceName.trim()) return;
    const space = await addSpace({ name: newSpaceName.trim() });
    setNewSpaceName("");
    setAddingSpace(false);
    handleSelectSpace(space.id);
  };

  const handleDeleteSpace = async (id: string) => {
    if (!confirm("Delete this space and all of its entries? This cannot be undone.")) return;
    await deleteSpace(id);
    setSpaceMenuOpen(null);
    void loadEntries();
  };

  const toggleExpandRow = (id: string) => {
    setExpandedListIds((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  const handleMoveEntry = async (entryId: string, delta: -1 | 1) => {
    if (!currentSpaceId || reordering) return;
    const result = reorderWithinPinnedGroup(entries, entryId, delta);
    if (!result) return;
    const previous = entries;
    setEntries(result.next);
    entriesCacheRef.current.set(entriesCacheKey, result.next);
    setReordering(true);
    try {
      await api.entries.reorder(currentSpaceId, result.pinned, result.groupIds);
    } catch {
      setEntries(previous);
      entriesCacheRef.current.set(entriesCacheKey, previous);
    } finally {
      setReordering(false);
    }
  };

  const pinnedIds = entries.filter((e) => e.pinned).map((e) => e.id);
  const unpinnedIds = entries.filter((e) => !e.pinned).map((e) => e.id);

  return (
    <div className="relative min-h-screen bg-[#F9F8F6] text-[#292825] dark:bg-[#191918] dark:text-[#EAE9E4]">
      <Wallpaper />
      <div className={`relative z-10 flex min-h-screen flex-col ${selectedEntryId ? "hidden" : ""}`}>
        {/* Header */}
        <header className="app-header flex flex-wrap items-center gap-2 border-b border-black/10 bg-[#FFFFFF]/85 px-3 py-2 backdrop-blur-xl dark:border-white/10 dark:bg-[#191918]/85">
          <button
            type="button"
            onClick={() => setEntered(false)}
            className="app-brand flex items-center gap-2 rounded-xl px-2.5 py-1.5 text-sm font-semibold text-[#292825] transition hover:bg-black/5 dark:text-[#EAE9E4] dark:hover:bg-white/10"
            title="Back to spaces"
            aria-label="Back to spaces"
          >
            <ArrowLeft size={17} className="text-[#4F46E5] dark:text-[#A5B4FC]" />
            <span className="hidden sm:inline">{settings.appName}</span>
          </button>

          <div className="relative ml-1 flex min-w-[100px] flex-1 items-center">
            <Search size={16} className="pointer-events-none absolute left-3 text-[#64635E] dark:text-[#9F9E96]" />
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={searchAllSpaces ? "Search every space…" : `Search in ${currentSpace?.name ?? "space"}…`}
              className="app-search ui-radius w-full border border-black/10 bg-[#FBFAF8] py-2 pl-9 pr-3 text-sm text-[#292825] outline-none placeholder:text-[#64635E]/70 focus:border-[#4F46E5] dark:border-white/10 dark:bg-[#202020] dark:text-[#EAE9E4] dark:placeholder:text-[#9F9E96]/70"
            />
          </div>
          <button
            type="button"
            onClick={() => setSearchAllSpaces((v) => !v)}
            aria-pressed={searchAllSpaces}
            className={`app-all-spaces ui-radius border px-3 py-2 text-xs font-semibold transition ${
              searchAllSpaces
                ? "border-transparent bg-[#4F46E5] text-white"
                : "border-black/10 text-[#64635E] hover:bg-black/5 dark:border-white/10 dark:text-[#9F9E96] dark:hover:bg-white/10"
            }`}
          >
            All spaces
          </button>

          {tagFilter && (
            <button
              type="button"
              onClick={() => setTagFilter(null)}
              className="flex items-center gap-1 rounded-full border border-black/10 bg-black/5 px-3 py-1.5 text-xs font-medium text-[#292825] dark:border-white/10 dark:bg-white/10 dark:text-[#EAE9E4]"
            >
              <TagIcon size={12} /> {tags.find((t) => t.id === tagFilter)?.name ?? "tag"}
              <X size={12} />
            </button>
          )}

          <button
            type="button"
            onClick={() => setSettingsOpen(true)}
            className="app-settings ui-radius border border-black/10 p-2.5 text-[#64635E] transition hover:bg-black/5 dark:border-white/10 dark:text-[#9F9E96] dark:hover:bg-white/10"
            title="Settings"
            aria-label="Settings"
          >
            <SettingsIcon size={18} />
          </button>
        </header>

        <div className="flex flex-1 flex-col md:flex-row">
          {/* Sidebar */}
          <aside className="flex shrink-0 gap-2 overflow-x-auto border-b border-black/10 bg-[#FFFFFF]/70 p-3 backdrop-blur-xl dark:border-white/10 dark:bg-[#202020]/70 md:w-60 md:flex-col md:overflow-y-auto md:border-b-0 md:border-r">
            {spaces.map((space) => {
              const isActive = !searchAllSpaces && currentSpaceId === space.id;
              const chipColors = isActive ? accessibleSpaceChipColors(space.color) : null;
              return (
                <div key={space.id} className="group relative shrink-0">
                  {editingSpace?.id === space.id ? (
                    <input
                      autoFocus
                      value={editingSpace.name}
                      onChange={(e) => setEditingSpace({ id: space.id, name: e.target.value })}
                      onBlur={async () => {
                        if (editingSpace.name.trim()) await renameSpace(space.id, { name: editingSpace.name.trim() });
                        setEditingSpace(null);
                      }}
                      onKeyDown={(e) => e.key === "Enter" && (e.target as HTMLInputElement).blur()}
                      className="ui-radius w-full border border-black/10 bg-white px-3 py-2 text-sm dark:border-white/20 dark:bg-neutral-800 dark:text-white"
                    />
                  ) : (
                    <button
                      type="button"
                      onClick={() => handleSelectSpace(space.id)}
                      onDoubleClick={() => setEditingSpace({ id: space.id, name: space.name })}
                      className={`ui-radius flex w-full items-center gap-2 px-3 py-2.5 text-left text-sm font-medium transition ${
                        isActive
                          ? ""
                          : "text-[#292825] hover:bg-black/5 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                      }`}
                      style={
                        chipColors
                          ? { background: chipColors.bg, color: chipColors.fg }
                          : undefined
                      }
                    >
                      <span>{space.icon}</span>
                      <span className="truncate">{space.name}</span>
                      <span
                        className="ml-auto text-xs font-medium"
                        style={
                          chipColors
                            ? { color: chipColors.countFg }
                            : undefined
                        }
                      >
                        {space.entryCount ?? 0}
                      </span>
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => setSpaceMenuOpen(spaceMenuOpen === space.id ? null : space.id)}
                    className="absolute -right-1 -top-1 hidden h-5 w-5 items-center justify-center rounded-full bg-red-600 text-[10px] text-white group-hover:flex"
                    title="Delete space"
                  >
                    <Trash2
                      size={11}
                      onClick={(e) => {
                        e.stopPropagation();
                        void handleDeleteSpace(space.id);
                      }}
                    />
                  </button>
                </div>
              );
            })}

            {addingSpace ? (
              <input
                autoFocus
                value={newSpaceName}
                onChange={(e) => setNewSpaceName(e.target.value)}
                onBlur={() => void handleCreateSpace()}
                onKeyDown={(e) => e.key === "Enter" && void handleCreateSpace()}
                placeholder="Space name"
                className="ui-radius shrink-0 border border-black/10 bg-white px-3 py-2 text-sm dark:border-white/20 dark:bg-neutral-800 dark:text-white"
              />
            ) : (
              <button
                type="button"
                onClick={() => setAddingSpace(true)}
                className="ui-radius flex shrink-0 items-center gap-2 border border-dashed border-black/20 px-3 py-2.5 text-sm text-[#64635E] transition hover:border-black/40 hover:text-[#292825] dark:border-white/20 dark:text-[#9F9E96] dark:hover:border-white/40 dark:hover:text-[#EAE9E4]"
              >
                <Plus size={15} /> New space
              </button>
            )}
          </aside>

          {/* Main content */}
          <main className="flex-1 p-4 md:p-6">
            {scopedFilterTags.length > 0 && (
              <div className="mb-4 flex flex-wrap gap-2">
                {scopedFilterTags.map((tag) => {
                  const selected = tagFilter === tag.id;
                  const chip = accessibleTagChipColors(tag.color, isDark, selected);
                  return (
                    <button
                      key={tag.id}
                      type="button"
                      onClick={() => setTagFilter(selected ? null : tag.id)}
                      aria-pressed={selected}
                      className="rounded-full border px-3 py-1 text-xs font-medium transition"
                      style={{
                        background: chip.container,
                        color: chip.content,
                        borderColor: chip.border,
                      }}
                    >
                      {tag.name}
                    </button>
                  );
                })}
              </div>
            )}

            <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-lg font-bold text-[#292825] dark:text-[#EAE9E4]">
                {searchAllSpaces ? "All spaces" : currentSpace?.name ?? "Select a space"}
              </h2>

              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => setReorderMode((v) => !v)}
                  disabled={!canReorderEntries}
                  aria-pressed={activeReorderMode}
                  title={
                    canReorderEntries
                      ? activeReorderMode
                        ? "Exit reorder mode"
                        : "Reorder entries"
                      : "Select a single space with 2+ entries and clear filters to reorder"
                  }
                  className={`ui-radius flex items-center gap-1.5 border px-2.5 py-1.5 text-xs font-semibold transition disabled:opacity-40 ${
                    activeReorderMode
                      ? "border-transparent bg-[#4F46E5] text-white"
                      : "border-black/10 bg-[#FFFFFF] text-[#64635E] hover:text-[#292825] dark:border-white/10 dark:bg-[#202020] dark:text-[#9F9E96] dark:hover:text-[#EAE9E4]"
                  }`}
                >
                  <ArrowUpDown size={13} />
                  <span>{activeReorderMode ? "Done" : "Reorder"}</span>
                </button>

                {/* Cards | List segmented toggle */}
                <div
                  role="group"
                  aria-label="Layout mode"
                  className="inline-flex rounded-xl border border-black/10 bg-[#FFFFFF] p-0.5 dark:border-white/10 dark:bg-[#202020]"
                >
                  <button
                    type="button"
                    onClick={() => setViewMode("cards")}
                    aria-pressed={viewMode === "cards"}
                    className={`flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-semibold transition ${
                      viewMode === "cards"
                        ? "bg-[#4F46E5] text-white"
                        : "text-[#64635E] hover:text-[#292825] dark:text-[#9F9E96] dark:hover:text-[#EAE9E4]"
                    }`}
                  >
                    <LayoutGrid size={13} />
                    <span>Cards</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setViewMode("list")}
                    aria-pressed={viewMode === "list"}
                    className={`flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-semibold transition ${
                      viewMode === "list"
                        ? "bg-[#4F46E5] text-white"
                        : "text-[#64635E] hover:text-[#292825] dark:text-[#9F9E96] dark:hover:text-[#EAE9E4]"
                    }`}
                  >
                    <List size={13} />
                    <span>List</span>
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() => void handleCreateEntry()}
                  disabled={!currentSpaceId}
                  className="ui-radius flex items-center gap-1.5 bg-[#4F46E5] px-3.5 py-2 text-sm font-semibold text-white shadow-sm transition hover:bg-[#4338CA] disabled:opacity-40"
                >
                  <Plus size={16} /> New entry
                </button>
              </div>
            </div>

            {activeReorderMode && (
              <div className="ui-radius mb-4 flex items-center justify-between gap-2 border border-[#4F46E5]/30 bg-[#4F46E5]/10 px-3.5 py-2 text-xs text-[#292825] dark:text-[#EAE9E4]">
                <span>
                  Reorder mode — use the arrows on each entry. Pinned and regular entries stay in their own groups.
                </span>
                <button
                  type="button"
                  onClick={() => setReorderMode(false)}
                  className="shrink-0 font-semibold text-[#4F46E5] hover:underline dark:text-[#A5B4FC]"
                >
                  Done
                </button>
              </div>
            )}

            {entriesLoading ? (
              <p className="text-sm text-[#64635E] dark:text-[#9F9E96]">Loading entries…</p>
            ) : entries.length === 0 ? (
              <div className="ui-radius flex flex-col items-center justify-center gap-2 border border-dashed border-black/15 p-14 text-center text-[#64635E] dark:border-white/15 dark:text-[#9F9E96]">
                <Sparkles size={22} className="text-[#4F46E5] dark:text-[#A5B4FC]" />
                <p>No entries yet. Create your first one.</p>
              </div>
            ) : viewMode === "cards" ? (
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                {entries.map((entry) => {
                  const entrySpace = spaces.find((s) => s.id === entry.spaceId);
                  const accentBarColor = entrySpace?.color ?? "#4F46E5";
                  const groupList = entry.pinned ? pinnedIds : unpinnedIds;
                  const groupIndex = groupList.indexOf(entry.id);
                  const isSinglePinned = entry.pinned && groupList.length <= 1;
                  const canMoveUp = groupIndex > 0;
                  const canMoveDown = groupIndex >= 0 && groupIndex < groupList.length - 1;
                  return (
                    <div
                      key={entry.id}
                      role="button"
                      tabIndex={0}
                      onClick={() => {
                        if (!activeReorderMode) openEntry(entry.id);
                      }}
                      onKeyDown={(e) => {
                        if (!activeReorderMode && (e.key === "Enter" || e.key === " ")) {
                          e.preventDefault();
                          openEntry(entry.id);
                        }
                      }}
                      className={`ui-radius group flex flex-col overflow-hidden border border-black/10 bg-[#FFFFFF] text-left shadow-sm transition dark:border-white/10 dark:bg-[#202020] ${
                        activeReorderMode
                          ? "cursor-default ring-1 ring-[#4F46E5]/25"
                          : "cursor-pointer hover:-translate-y-0.5 hover:shadow-md"
                      }`}
                    >
                      {(() => {
                        const safeCover = sanitizeSafeUrl(entry.coverImage, { allowDataImage: true });
                        return safeCover ? (
                          <div
                            className="h-32 w-full bg-cover bg-center"
                            style={{ backgroundImage: `url("${safeCover.replace(/"/g, "%22")}")` }}
                          />
                        ) : (
                        <div
                          className="h-1 w-full shrink-0"
                          style={{ background: accentBarColor }}
                          aria-hidden="true"
                        />
                        );
                      })()}
                      <div className="flex flex-1 flex-col gap-1.5 p-4">
                        <div className="flex items-start justify-between gap-2">
                          <h3 className="line-clamp-1 font-semibold text-[#292825] dark:text-[#EAE9E4]">
                            {entry.title}
                          </h3>
                          {activeReorderMode ? (
                            isSinglePinned ? (
                              <div
                                className="flex h-[25px] w-[54px] shrink-0 items-center justify-end pr-1"
                                title="Pinned entry"
                              >
                                <Pin size={14} className="shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" aria-label="Pinned entry" />
                              </div>
                            ) : (
                              <div className="flex shrink-0 items-center gap-1">
                                <button
                                  type="button"
                                  disabled={!canMoveUp || reordering}
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    void handleMoveEntry(entry.id, -1);
                                  }}
                                  aria-label={`Move ${entry.title} earlier`}
                                  className="rounded-lg border border-black/10 p-1 text-[#292825] transition hover:bg-black/5 disabled:opacity-30 dark:border-white/10 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                                >
                                  <ArrowUp size={13} />
                                </button>
                                <button
                                  type="button"
                                  disabled={!canMoveDown || reordering}
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    void handleMoveEntry(entry.id, 1);
                                  }}
                                  aria-label={`Move ${entry.title} later`}
                                  className="rounded-lg border border-black/10 p-1 text-[#292825] transition hover:bg-black/5 disabled:opacity-30 dark:border-white/10 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                                >
                                  <ArrowDown size={13} />
                                </button>
                              </div>
                            )
                          ) : (
                            entry.pinned && (
                              <Pin size={14} className="shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" />
                            )
                          )}
                        </div>
                        <p className="line-clamp-3 text-xs leading-relaxed text-[#64635E] dark:text-[#9F9E96]">
                          {plainTextPreview(entry.content) || "No content yet."}
                        </p>
                        <div className="mt-auto flex flex-wrap items-center gap-1.5 pt-2.5">
                          {entry.tags.slice(0, 3).map((tag) => {
                            const chip = accessibleTagChipColors(tag.color, isDark, false);
                            return (
                              <span
                                key={tag.id}
                                className="rounded-full border px-2 py-0.5 text-[10px] font-medium"
                                style={{
                                  background: chip.container,
                                  color: chip.content,
                                  borderColor: chip.border,
                                }}
                              >
                                {tag.name}
                              </span>
                            );
                          })}
                          <span className="ml-auto text-[10px] text-[#64635E] dark:text-[#9F9E96]">
                            {timeAgo(entry.updatedAt)}
                          </span>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                {entries.map((entry) => {
                  const entrySpace = spaces.find((s) => s.id === entry.spaceId);
                  const accentBarColor = entrySpace?.color ?? "#4F46E5";
                  const expanded = Boolean(expandedListIds[entry.id]);
                  const preview = plainTextPreview(entry.content) || "No content yet.";
                  const groupList = entry.pinned ? pinnedIds : unpinnedIds;
                  const groupIndex = groupList.indexOf(entry.id);
                  const isSinglePinned = entry.pinned && groupList.length <= 1;
                  const canMoveUp = groupIndex > 0;
                  const canMoveDown = groupIndex >= 0 && groupIndex < groupList.length - 1;
                  return (
                    <div
                      key={entry.id}
                      onClick={() => {
                        if (!activeReorderMode) openEntry(entry.id);
                      }}
                      role="button"
                      tabIndex={0}
                      onKeyDown={(e) => {
                        if (!activeReorderMode && (e.key === "Enter" || e.key === " ")) {
                          e.preventDefault();
                          openEntry(entry.id);
                        }
                      }}
                      className={`ui-radius group flex overflow-hidden border border-black/10 bg-[#FFFFFF] text-left shadow-sm transition dark:border-white/10 dark:bg-[#202020] ${
                        activeReorderMode
                          ? "cursor-default ring-1 ring-[#4F46E5]/25"
                          : "cursor-pointer hover:border-[#4F46E5]/50 dark:hover:border-[#A5B4FC]/40"
                      }`}
                    >
                      <div
                        className="w-1 shrink-0"
                        style={{ background: accentBarColor }}
                        aria-hidden="true"
                      />
                      <div className="flex min-w-0 flex-1 flex-col gap-1.5 px-4 py-3">
                        <div className="flex items-start justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-2">
                            {entry.pinned && !(activeReorderMode && isSinglePinned) && (
                              <Pin size={13} className="shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" />
                            )}
                            <h3 className="truncate font-semibold text-[#292825] dark:text-[#EAE9E4]">
                              {entry.title}
                            </h3>
                          </div>
                          <div className="flex shrink-0 items-center gap-2">
                            <span className="text-[11px] text-[#64635E] dark:text-[#9F9E96]">
                              {timeAgo(entry.updatedAt)}
                            </span>
                            {activeReorderMode ? (
                              isSinglePinned ? (
                                <div
                                  className="flex h-[26px] w-[56px] shrink-0 items-center justify-end pr-1"
                                  title="Pinned entry"
                                >
                                  <Pin size={14} className="shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" aria-label="Pinned entry" />
                                </div>
                              ) : (
                                <div className="flex items-center gap-1">
                                  <button
                                    type="button"
                                    disabled={!canMoveUp || reordering}
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      void handleMoveEntry(entry.id, -1);
                                    }}
                                    aria-label={`Move ${entry.title} up`}
                                    className="rounded-lg border border-black/10 p-1 text-[#292825] transition hover:bg-black/5 disabled:opacity-30 dark:border-white/10 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                                  >
                                    <ArrowUp size={14} />
                                  </button>
                                  <button
                                    type="button"
                                    disabled={!canMoveDown || reordering}
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      void handleMoveEntry(entry.id, 1);
                                    }}
                                    aria-label={`Move ${entry.title} down`}
                                    className="rounded-lg border border-black/10 p-1 text-[#292825] transition hover:bg-black/5 disabled:opacity-30 dark:border-white/10 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                                  >
                                    <ArrowDown size={14} />
                                  </button>
                                </div>
                              )
                            ) : (
                              <button
                                type="button"
                                aria-label={expanded ? `Collapse ${entry.title}` : `Expand ${entry.title}`}
                                aria-expanded={expanded}
                                onClick={(e) => {
                                  e.stopPropagation();
                                  toggleExpandRow(entry.id);
                                }}
                                className="rounded-lg p-1 text-[#64635E] transition hover:bg-black/5 hover:text-[#292825] dark:text-[#9F9E96] dark:hover:bg-white/10 dark:hover:text-[#EAE9E4]"
                              >
                                {expanded ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
                              </button>
                            )}
                          </div>
                        </div>

                        <p
                          className={`text-xs leading-relaxed text-[#64635E] transition-all dark:text-[#9F9E96] ${
                            expanded ? "line-clamp-8" : "line-clamp-2"
                          }`}
                        >
                          {preview}
                        </p>

                        {entry.tags.length > 0 && (
                          <div className="flex flex-wrap items-center gap-1.5 pt-0.5">
                            {entry.tags.slice(0, 3).map((tag) => {
                              const chip = accessibleTagChipColors(tag.color, isDark, false);
                              return (
                                <span
                                  key={tag.id}
                                  className="rounded-full border px-2 py-0.5 text-[10px] font-medium"
                                  style={{
                                    background: chip.container,
                                    color: chip.content,
                                    borderColor: chip.border,
                                  }}
                                >
                                  {tag.name}
                                </span>
                              );
                            })}
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </main>
        </div>
      </div>

      {selectedEntryId && (
        <EntryEditor
          entryId={selectedEntryId}
          onClose={() => {
            closeEntry();
            void loadEntries({ background: true });
          }}
          onSaved={() => {
            void loadEntries({ background: true });
          }}
          onDeleted={() => {
            entriesCacheRef.current.clear();
            closeEntry();
            void loadEntries({ background: true });
          }}
        />
      )}

      {settingsOpen && <SettingsPanel onClose={() => setSettingsOpen(false)} />}
    </div>
  );
}
