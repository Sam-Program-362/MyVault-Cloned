"use client";

import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import {
  AlertCircle,
  Check,
  Code2,
  Eye,
  FileDown,
  FileUp,
  FolderOpen,
  ImagePlus,
  Loader2,
  MoreVertical,
  Pin,
  PinOff,
  Redo2,
  Replace,
  Search,
  Trash2,
  Undo2,
  Upload,
  X,
} from "lucide-react";
import { api } from "@/lib/api";
import { sanitizeSafeUrl } from "@/lib/security";
import type { Entry, StoredMediaAsset, Tag } from "@/lib/types";
import TagPicker from "@/components/TagPicker";
import Markdown from "@/components/Markdown";

const MAX_UNDO_HISTORY = 100;

function searchRegex(query: string, wholeWord: boolean, flags: string) {
  if (!query) return null;
  const escaped = query.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  return new RegExp(wholeWord ? `\\b${escaped}\\b` : escaped, flags);
}

function safeMarkdownFilename(rawTitle: string): string {
  const cleaned = rawTitle
    .trim()
    .replace(/[<>:"/\\|?*\u0000-\u001F]+/g, "")
    .replace(/\s+/g, " ")
    .slice(0, 80)
    .trim();
  return `${cleaned || "untitled-entry"}.md`;
}

interface Props {
  entryId: string;
  onClose: () => void;
  onSaved: () => void;
  onDeleted: () => void;
}

type Draft = { title: string; content: string };
type EntryPatch = Partial<Entry> & { tagIds?: string[] };

type SaveState = "saving" | "saved" | "error";

export default function EntryEditor({ entryId, onClose, onSaved, onDeleted }: Props) {
  const [entry, setEntry] = useState<Entry | null>(null);
  const [loadError, setLoadError] = useState(false);
  const [title, setTitle] = useState("");
  const [content, setContent] = useState("");
  const [coverImage, setCoverImage] = useState<string | null>(null);
  const [coverLightboxOpen, setCoverLightboxOpen] = useState(false);
  const [pinned, setPinned] = useState(false);
  const [entryTags, setEntryTags] = useState<Tag[]>([]);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [saveState, setSaveState] = useState<SaveState>("saved");
  const [closing, setClosing] = useState(false);
  const [uploadingCover, setUploadingCover] = useState(false);
  const [uploadingInline, setUploadingInline] = useState(false);
  const [importingFile, setImportingFile] = useState(false);
  const [creatingTag, setCreatingTag] = useState(false);

  const [undoStack, setUndoStack] = useState<string[]>([]);
  const [redoStack, setRedoStack] = useState<string[]>([]);
  const undoStackRef = useRef<string[]>([]);
  const redoStackRef = useRef<string[]>([]);

  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);
  const [imageChooserOpen, setImageChooserOpen] = useState(false);
  const [vaultPickerOpen, setVaultPickerOpen] = useState(false);
  const [vaultAssets, setVaultAssets] = useState<StoredMediaAsset[]>([]);
  const [vaultLoading, setVaultLoading] = useState(false);
  const [vaultError, setVaultError] = useState<string | null>(null);

  const [findOpen, setFindOpen] = useState(false);
  const [findQuery, setFindQuery] = useState("");
  const [replaceQuery, setReplaceQuery] = useState("");
  const [wholeWord, setWholeWord] = useState(false);

  const [pendingImport, setPendingImport] = useState<string | null>(null);
  const [pendingImportName, setPendingImportName] = useState("");

  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const highlightRef = useRef<HTMLDivElement>(null);
  const coverInputRef = useRef<HTMLInputElement>(null);
  const inlineImageInputRef = useRef<HTMLInputElement>(null);
  const importInputRef = useRef<HTMLInputElement>(null);
  const previewButtonRef = useRef<HTMLButtonElement>(null);
  const previewCloseRef = useRef<HTMLButtonElement>(null);
  const saveTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const draftRef = useRef<Draft>({ title: "", content: "" });
  const dirtyDraft = useRef(false);
  const saveQueue = useRef<Promise<void>>(Promise.resolve());
  const draftSave = useRef<Promise<void> | null>(null);
  const pendingSaves = useRef(0);
  const failedPatches = useRef<EntryPatch>({});
  const onSavedRef = useRef(onSaved);

  useEffect(() => {
    onSavedRef.current = onSaved;
  }, [onSaved]);

  // Lock background document scroll so mobile Firefox keyboard resize never reveals the underlying list.
  useEffect(() => {
    const html = document.documentElement;
    const body = document.body;
    const prevHtmlOverflow = html.style.overflow;
    const prevBodyOverflow = body.style.overflow;
    html.style.overflow = "hidden";
    body.style.overflow = "hidden";
    return () => {
      html.style.overflow = prevHtmlOverflow;
      body.style.overflow = prevBodyOverflow;
    };
  }, []);

  useEffect(() => {
    let active = true;
    api.entries.get(entryId).then((data) => {
      if (!active) return;
      setEntry(data);
      setTitle(data.title);
      setContent(data.content);
      undoStackRef.current = [];
      redoStackRef.current = [];
      setUndoStack([]);
      setRedoStack([]);
      draftRef.current = { title: data.title, content: data.content };
      setCoverImage(data.coverImage);
      setPinned(data.pinned);
      setEntryTags(data.tags);
    }).catch(() => {
      if (active) setLoadError(true);
    });
    return () => {
      active = false;
    };
  }, [entryId]);

  useEffect(() => () => {
    if (saveTimer.current) clearTimeout(saveTimer.current);
  }, []);

  useEffect(() => {
    if (!previewOpen) return;
    previewCloseRef.current?.focus();
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        setPreviewOpen(false);
        previewButtonRef.current?.focus();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [previewOpen]);

  useEffect(() => {
    if (!coverLightboxOpen && !imageChooserOpen && !menuOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        if (menuOpen) setMenuOpen(false);
        if (coverLightboxOpen) setCoverLightboxOpen(false);
        if (imageChooserOpen) {
          setImageChooserOpen(false);
          setVaultPickerOpen(false);
        }
      }
    };
    const onPointerDown = (event: MouseEvent) => {
      if (menuOpen && menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setMenuOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("mousedown", onPointerDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("mousedown", onPointerDown);
    };
  }, [coverLightboxOpen, imageChooserOpen, menuOpen]);

  // Serialize patches so a slower earlier save can never overwrite a later one.
  const persist = useCallback((patch: EntryPatch) => {
    setSaveState("saving");
    pendingSaves.current += 1;
    const request = saveQueue.current.then(async () => {
      await api.entries.update(entryId, patch);
    });
    saveQueue.current = request.then(() => undefined, () => undefined);
    return request.then(() => {
      pendingSaves.current -= 1;
      // A later successful patch supersedes an earlier failed value for the same field.
      const remaining = { ...failedPatches.current };
      for (const key of Object.keys(patch) as (keyof EntryPatch)[]) delete remaining[key];
      failedPatches.current = remaining;
      if (!dirtyDraft.current && pendingSaves.current === 0 && Object.keys(remaining).length === 0) setSaveState("saved");
      onSavedRef.current();
    }, (error: unknown) => {
      pendingSaves.current -= 1;
      failedPatches.current = { ...failedPatches.current, ...patch };
      setSaveState("error");
      throw error;
    });
  }, [entryId]);

  const scheduleDraftSave = useCallback((draft: Draft) => {
    dirtyDraft.current = true;
    setSaveState("saving");
    if (saveTimer.current) clearTimeout(saveTimer.current);
    saveTimer.current = setTimeout(() => {
      saveTimer.current = null;
      dirtyDraft.current = false;
      draftSave.current = persist(draft);
      void draftSave.current.catch(() => {
        dirtyDraft.current = true;
      });
    }, 700);
  }, [persist]);

  const updateTitle = (nextTitle: string) => {
    setTitle(nextTitle);
    draftRef.current = { ...draftRef.current, title: nextTitle };
    scheduleDraftSave(draftRef.current);
  };

  const applyContent = useCallback(
    (nextContent: string, recordHistory = true) => {
      const prevContent = draftRef.current.content;
      if (recordHistory && nextContent !== prevContent) {
        const nextUndo = [...undoStackRef.current.slice(-(MAX_UNDO_HISTORY - 1)), prevContent];
        undoStackRef.current = nextUndo;
        redoStackRef.current = [];
        setUndoStack(nextUndo);
        setRedoStack([]);
      }
      setContent(nextContent);
      draftRef.current = { ...draftRef.current, content: nextContent };
      scheduleDraftSave(draftRef.current);
    },
    [scheduleDraftSave],
  );

  const updateContent = (nextContent: string) => {
    applyContent(nextContent, true);
  };

  const handleUndo = useCallback(() => {
    const stack = undoStackRef.current;
    if (stack.length === 0) return;
    const previous = stack[stack.length - 1];
    const current = draftRef.current.content;
    const nextUndo = stack.slice(0, -1);
    const nextRedo = [...redoStackRef.current.slice(-(MAX_UNDO_HISTORY - 1)), current];
    undoStackRef.current = nextUndo;
    redoStackRef.current = nextRedo;
    setUndoStack(nextUndo);
    setRedoStack(nextRedo);
    setContent(previous);
    draftRef.current = { ...draftRef.current, content: previous };
    scheduleDraftSave(draftRef.current);
  }, [scheduleDraftSave]);

  const handleRedo = useCallback(() => {
    const stack = redoStackRef.current;
    if (stack.length === 0) return;
    const next = stack[stack.length - 1];
    const current = draftRef.current.content;
    const nextRedo = stack.slice(0, -1);
    const nextUndo = [...undoStackRef.current.slice(-(MAX_UNDO_HISTORY - 1)), current];
    undoStackRef.current = nextUndo;
    redoStackRef.current = nextRedo;
    setUndoStack(nextUndo);
    setRedoStack(nextRedo);
    setContent(next);
    draftRef.current = { ...draftRef.current, content: next };
    scheduleDraftSave(draftRef.current);
  }, [scheduleDraftSave]);

  const handleExportMarkdown = () => {
    const trimmedTitle = title.trim();
    const body = content;
    const exportedText =
      trimmedTitle && !body.trimStart().startsWith(`# ${trimmedTitle}`)
        ? `# ${trimmedTitle}\n\n${body}`
        : body;
    const blob = new Blob([exportedText], { type: "text/markdown;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = safeMarkdownFilename(trimmedTitle || "untitled-entry");
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleClose = async () => {
    if (closing || uploadingCover || uploadingInline || importingFile || creatingTag) return;
    setClosing(true);
    if (saveTimer.current) {
      clearTimeout(saveTimer.current);
      saveTimer.current = null;
    }
    // Wait for in-flight changes, then retry the latest draft or other failed patches.
    await draftSave.current?.catch(() => undefined);
    await saveQueue.current;
    if (dirtyDraft.current) {
      dirtyDraft.current = false;
      try {
        await persist(draftRef.current);
      } catch {
        dirtyDraft.current = true;
        setClosing(false);
        return;
      }
    }
    await saveQueue.current;
    if (Object.keys(failedPatches.current).length > 0) {
      try {
        await persist({ ...failedPatches.current });
      } catch {
        setClosing(false);
        return;
      }
    }
    onClose();
  };

  const handleTagsChange = (next: Tag[]) => {
    setEntryTags(next);
    void persist({ tagIds: next.map((tag) => tag.id) }).catch(() => undefined);
  };

  const togglePin = () => {
    const next = !pinned;
    setPinned(next);
    void persist({ pinned: next }).catch(() => undefined);
  };

  const handleCoverUpload = async (file: File) => {
    setUploadingCover(true);
    try {
      const { url } = await api.upload(file);
      setCoverImage(url);
      await persist({ coverImage: url });
    } catch (err) {
      alert(err instanceof Error ? err.message : "Upload failed");
    } finally {
      setUploadingCover(false);
    }
  };

  const removeCover = () => {
    setCoverImage(null);
    setCoverLightboxOpen(false);
    void persist({ coverImage: null }).catch(() => undefined);
  };

  const insertImageMarkdownAtCursor = (url: string, rawName: string) => {
    const alt = rawName.replace(/\.[^.]+$/, "").replace(/[\[\]]/g, "").trim() || "image";
    const snippet = `![${alt}](${url})`;
    const el = textareaRef.current;
    if (el) {
      const start = el.selectionStart ?? content.length;
      const end = el.selectionEnd ?? content.length;
      const prefix = start > 0 && content[start - 1] !== "\n" ? "\n" : "";
      const suffix = end < content.length && content[end] !== "\n" ? "\n" : "";
      const next = content.slice(0, start) + prefix + snippet + suffix + content.slice(end);
      updateContent(next);
      requestAnimationFrame(() => {
        const cursor = start + prefix.length + snippet.length;
        el.focus();
        el.setSelectionRange(cursor, cursor);
      });
    } else {
      updateContent(content ? `${content}\n\n${snippet}` : snippet);
    }
  };

  const handleInlineImageUpload = async (file: File) => {
    setUploadingInline(true);
    try {
      const { url } = await api.upload(file);
      insertImageMarkdownAtCursor(url, file.name);
    } catch (err) {
      alert(err instanceof Error ? err.message : "Image upload failed");
    } finally {
      setUploadingInline(false);
    }
  };

  const openVaultLibraryPicker = async () => {
    setVaultPickerOpen(true);
    setVaultLoading(true);
    setVaultError(null);
    try {
      const summary = await api.storage.get();
      setVaultAssets(summary.items ?? []);
    } catch (err) {
      setVaultError(err instanceof Error ? err.message : "Couldn’t load Vault Library.");
    } finally {
      setVaultLoading(false);
    }
  };

  const handleSelectVaultAsset = (asset: StoredMediaAsset) => {
    insertImageMarkdownAtCursor(asset.url, asset.fileName);
    setImageChooserOpen(false);
    setVaultPickerOpen(false);
  };

  const handleDelete = async () => {
    if (closing || uploadingCover || uploadingInline || importingFile || creatingTag) return;
    if (!confirm("Delete this entry permanently?")) return;
    setClosing(true);
    if (saveTimer.current) clearTimeout(saveTimer.current);
    saveTimer.current = null;
    try {
      await saveQueue.current;
      await api.entries.remove(entryId);
      dirtyDraft.current = false;
      onDeleted();
    } catch (error) {
      // A failed deletion must not silently cancel a pending draft save.
      setClosing(false);
      if (dirtyDraft.current) scheduleDraftSave(draftRef.current);
      alert(error instanceof Error ? error.message : "Couldn’t delete this entry.");
    }
  };

  const handleImportFile = async (file: File) => {
    const ok = /\.(txt|md|markdown)$/i.test(file.name) || file.type.startsWith("text/");
    if (!ok) {
      alert("Only .txt or .md files can be imported into an entry.");
      return;
    }
    setImportingFile(true);
    try {
      const text = await file.text();
      if (!content.trim()) {
        updateContent(text);
        if (!title.trim() || title === "Untitled entry") {
          updateTitle(file.name.replace(/\.[^.]+$/, ""));
        }
      } else {
        setPendingImport(text);
        setPendingImportName(file.name);
      }
    } catch (error) {
      alert(error instanceof Error ? error.message : "Couldn’t read this file.");
    } finally {
      setImportingFile(false);
    }
  };

  const resolveImport = (mode: "replace" | "insert" | "cancel") => {
    if (mode === "replace" && pendingImport !== null) {
      updateContent(pendingImport);
    } else if (mode === "insert" && pendingImport !== null) {
      const el = textareaRef.current;
      if (el) {
        const start = el.selectionStart ?? content.length;
        const end = el.selectionEnd ?? content.length;
        updateContent(content.slice(0, start) + pendingImport + content.slice(end));
      } else {
        updateContent(`${content}\n\n${pendingImport}`);
      }
    }
    setPendingImport(null);
    setPendingImportName("");
  };

  const matchCount = useMemo(() => {
    const re = searchRegex(findQuery, wholeWord, "gi");
    return re ? (content.match(re) ?? []).length : 0;
  }, [content, findQuery, wholeWord]);

  const highlightedContent = useMemo(() => {
    const re = findOpen ? searchRegex(findQuery, wholeWord, "gi") : null;
    if (!re || !content) return null;
    const parts: ReactNode[] = [];
    let lastIndex = 0;
    let match: RegExpExecArray | null;
    while ((match = re.exec(content))) {
      parts.push(content.slice(lastIndex, match.index));
      parts.push(<mark key={match.index}>{match[0]}</mark>);
      lastIndex = match.index + match[0].length;
    }
    parts.push(content.slice(lastIndex), "\u200b");
    return parts;
  }, [content, findOpen, findQuery, wholeWord]);

  useEffect(() => {
    if (highlightRef.current && textareaRef.current) {
      highlightRef.current.scrollTop = textareaRef.current.scrollTop;
      highlightRef.current.scrollLeft = textareaRef.current.scrollLeft;
    }
  }, [content, findOpen, findQuery, wholeWord]);

  const selectNextMatch = (text: string, from: number) => {
    const el = textareaRef.current;
    const re = searchRegex(findQuery, wholeWord, "gi");
    if (!el || !re) return;
    re.lastIndex = from;
    let match = re.exec(text);
    if (!match) {
      re.lastIndex = 0;
      match = re.exec(text);
    }
    if (match) {
      el.focus();
      el.setSelectionRange(match.index, match.index + match[0].length);
      const lineHeight = parseFloat(window.getComputedStyle(el).lineHeight) || 24;
      const linesBefore = text.slice(0, match.index).split("\n").length;
      el.scrollTop = Math.max(0, (linesBefore - 3) * lineHeight);
      if (highlightRef.current) highlightRef.current.scrollTop = el.scrollTop;
    }
  };

  const findNext = () => selectNextMatch(content, textareaRef.current?.selectionEnd ?? 0);

  const replaceCurrent = () => {
    const el = textareaRef.current;
    if (!el || !findQuery) return;
    const selected = content.slice(el.selectionStart, el.selectionEnd);
    const match = searchRegex(findQuery, wholeWord, "i")?.exec(selected);
    if (selected && match?.[0] === selected) {
      const start = el.selectionStart;
      const next = content.slice(0, start) + replaceQuery + content.slice(el.selectionEnd);
      updateContent(next);
      requestAnimationFrame(() => selectNextMatch(next, start + replaceQuery.length));
    } else {
      findNext();
    }
  };

  const replaceAll = () => {
    const re = searchRegex(findQuery, wholeWord, "gi");
    if (re) updateContent(content.replace(re, () => replaceQuery));
  };

  if (!entry) {
    return (
      <div className="entry-editor items-center justify-center">
        {loadError ? (
          <div className="flex flex-col items-center gap-3 text-sm">
            <p>Couldn’t open this entry.</p>
            <button type="button" onClick={onClose} className="editor-find-action">Go back</button>
          </div>
        ) : <Loader2 className="animate-spin" size={24} aria-label="Loading entry" />}
      </div>
    );
  }

  const closePreview = () => {
    setPreviewOpen(false);
    previewButtonRef.current?.focus();
  };
  const processing = uploadingCover || uploadingInline || importingFile || creatingTag;
  const displayedSaveState = processing && saveState !== "error" ? "saving" : saveState;
  const safeCoverImage = sanitizeSafeUrl(coverImage, { allowDataImage: true });

  return (
    <div className={`entry-editor ${previewOpen ? "is-preview-open" : ""}`} aria-label="Entry editor">
      <header className="editor-toolbar">
        <div className="editor-toolbar-start">
          <button type="button" onClick={handleClose} disabled={closing || processing} className="editor-icon-button" aria-label="Close editor" title="Close editor">
            <X size={19} />
          </button>
          <div className={`editor-save-status ${displayedSaveState === "error" ? "is-error" : ""}`} role="status" aria-live="polite" title={displayedSaveState === "error" ? "Couldn’t save. Try closing again." : undefined}>
            {displayedSaveState === "saving" ? <Loader2 size={13} className="animate-spin" /> : displayedSaveState === "saved" ? <Check size={13} /> : <AlertCircle size={14} />}
            <span>{displayedSaveState === "saving" ? "Saving…" : displayedSaveState === "saved" ? "Saved" : "Couldn’t save"}</span>
          </div>
        </div>
        <div className="editor-toolbar-actions" inert={closing}>
          <button
            type="button"
            onClick={handleUndo}
            disabled={undoStack.length === 0}
            className="editor-icon-button disabled:opacity-35"
            aria-label="Undo"
            title="Undo (Ctrl/Cmd+Z)"
          >
            <Undo2 size={17} />
          </button>
          <button
            type="button"
            onClick={handleRedo}
            disabled={redoStack.length === 0}
            className="editor-icon-button disabled:opacity-35"
            aria-label="Redo"
            title="Redo (Ctrl/Cmd+Shift+Z)"
          >
            <Redo2 size={17} />
          </button>
          <div className="editor-view-toggle" role="group" aria-label="Editor view">
            <button type="button" onClick={() => setPreviewOpen(false)} className={`editor-icon-button ${!previewOpen ? "is-active" : ""}`} aria-label="Write" aria-pressed={!previewOpen} title="Write">
              <Code2 size={17} />
            </button>
            <button ref={previewButtonRef} type="button" onClick={() => setPreviewOpen((open) => !open)} className={`editor-icon-button ${previewOpen ? "is-active" : ""}`} aria-label="Preview" aria-pressed={previewOpen} aria-expanded={previewOpen} aria-controls="entry-preview" title="Preview">
              <Eye size={17} />
            </button>
          </div>
          <button type="button" onClick={() => setFindOpen((open) => !open)} className={`editor-icon-button ${findOpen ? "is-active" : ""}`} aria-label="Find and replace" aria-pressed={findOpen} title="Find & replace">
            <Search size={17} />
          </button>
          <div ref={menuRef} className="relative">
            <button
              type="button"
              onClick={() => setMenuOpen((open) => !open)}
              className={`editor-icon-button ${menuOpen ? "is-active" : ""}`}
              aria-label="More entry actions"
              aria-haspopup="menu"
              aria-expanded={menuOpen}
              title="More actions"
            >
              <MoreVertical size={17} />
            </button>
            {menuOpen && (
              <div
                role="menu"
                className="pop-in ui-radius absolute right-0 top-full z-50 mt-1.5 w-56 border border-black/10 bg-white py-1.5 shadow-xl dark:border-white/10 dark:bg-[#242423]"
              >
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    togglePin();
                  }}
                  className="flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-[#292825] transition hover:bg-black/5 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                >
                  {pinned ? <PinOff size={15} className="text-[#4F46E5] dark:text-[#A5B4FC]" /> : <Pin size={15} />}
                  <span>{pinned ? "Unpin entry" : "Pin entry"}</span>
                </button>
                <button
                  type="button"
                  role="menuitem"
                  disabled={uploadingCover}
                  onClick={() => {
                    setMenuOpen(false);
                    coverInputRef.current?.click();
                  }}
                  className="flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-[#292825] transition hover:bg-black/5 disabled:opacity-40 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                >
                  <ImagePlus size={15} />
                  <span>{safeCoverImage ? "Change cover image" : "Add cover image"}</span>
                </button>
                <button
                  type="button"
                  role="menuitem"
                  disabled={uploadingInline}
                  onClick={() => {
                    setMenuOpen(false);
                    setVaultPickerOpen(false);
                    setImageChooserOpen(true);
                  }}
                  className="flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-[#292825] transition hover:bg-black/5 disabled:opacity-40 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                >
                  {uploadingInline ? <Loader2 size={15} className="animate-spin" /> : <ImagePlus size={15} />}
                  <span>Insert image into note</span>
                </button>
                <button
                  type="button"
                  role="menuitem"
                  disabled={importingFile}
                  onClick={() => {
                    setMenuOpen(false);
                    importInputRef.current?.click();
                  }}
                  className="flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-[#292825] transition hover:bg-black/5 disabled:opacity-40 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                >
                  <FileUp size={15} />
                  <span>Import text or Markdown</span>
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    handleExportMarkdown();
                  }}
                  className="flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-[#292825] transition hover:bg-black/5 dark:text-[#EAE9E4] dark:hover:bg-white/10"
                >
                  <FileDown size={15} />
                  <span>Export as Markdown (.md)</span>
                </button>
                <div className="my-1 border-t border-black/10 dark:border-white/10" />
                <button
                  type="button"
                  role="menuitem"
                  disabled={processing}
                  onClick={() => {
                    setMenuOpen(false);
                    void handleDelete();
                  }}
                  className="flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-red-600 transition hover:bg-red-50 disabled:opacity-40 dark:text-red-400 dark:hover:bg-red-500/10"
                >
                  <Trash2 size={15} />
                  <span>Delete entry</span>
                </button>
              </div>
            )}
          </div>
        </div>
      </header>

      {findOpen && (
        <div className="editor-find-bar" inert={closing}>
          <input value={findQuery} onChange={(event) => setFindQuery(event.target.value)} placeholder="Find word or phrase…" aria-label="Find word or phrase" className="editor-find-input" />
          <input value={replaceQuery} onChange={(event) => setReplaceQuery(event.target.value)} placeholder="Replace with…" aria-label="Replace with" className="editor-find-input" />
          <label className="editor-find-whole flex items-center gap-1.5 whitespace-nowrap">
            <input type="checkbox" checked={wholeWord} onChange={(event) => setWholeWord(event.target.checked)} />
            Whole word
          </label>
          <span aria-live="polite">{matchCount} match{matchCount === 1 ? "" : "es"}</span>
          <button type="button" onClick={findNext} className="editor-find-action">Find next</button>
          <button type="button" onClick={replaceCurrent} className="editor-find-action">Replace</button>
          <button type="button" onClick={replaceAll} className="editor-find-action editor-find-action-primary flex items-center gap-1">
            <Replace size={13} /> Replace all
          </button>
        </div>
      )}

      <div className="editor-workspace">
      <div className="editor-document" inert={closing}>
        {safeCoverImage ? (
          <div className="editor-cover-image">
            <button
              type="button"
              onClick={() => setCoverLightboxOpen(true)}
              className="block h-full w-full cursor-zoom-in border-0 bg-transparent p-0 text-left"
              aria-label="View full cover image"
              title="View full cover image"
            >
              {/* User-provided uploads can be local paths or remote URLs. */}
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={safeCoverImage} alt="Entry cover" />
            </button>
            <button type="button" onClick={removeCover} className="editor-cover-remove" aria-label="Remove cover image" title="Remove cover image"><X size={16} /></button>
          </div>
        ) : (
          <button type="button" onClick={() => coverInputRef.current?.click()} disabled={uploadingCover} className="editor-cover-add">
            {uploadingCover ? <Loader2 size={16} className="animate-spin" /> : <ImagePlus size={16} />}
            Add cover image <span className="opacity-70">(optional)</span>
          </button>
        )}
        <input ref={coverInputRef} type="file" accept="image/*" className="hidden" onChange={(event) => {
          if (event.target.files?.[0]) void handleCoverUpload(event.target.files[0]);
          event.target.value = "";
        }} />
        <input ref={inlineImageInputRef} type="file" accept="image/png,image/jpeg,image/webp,image/gif" className="hidden" onChange={(event) => {
          if (event.target.files?.[0]) void handleInlineImageUpload(event.target.files[0]);
          event.target.value = "";
        }} />
        <input ref={importInputRef} type="file" accept=".txt,.md,.markdown,text/plain,text/markdown" className="hidden" onChange={(event) => {
          if (event.target.files?.[0]) void handleImportFile(event.target.files[0]);
          event.target.value = "";
        }} />

        <div className="editor-paper">
          <div className="editor-meta">
            <input value={title} disabled={closing} onChange={(event) => updateTitle(event.target.value)} placeholder="Entry title / manual name" aria-label="Entry title" className="editor-title" />
            <div className="editor-tags"><TagPicker spaceId={entry.spaceId} selected={entryTags} onChange={handleTagsChange} onPendingChange={setCreatingTag} /></div>
          </div>
          <div className="editor-writing">
            {highlightedContent && <div ref={highlightRef} className="editor-highlight" aria-hidden="true">{highlightedContent}</div>}
            <textarea
              ref={textareaRef}
              value={content}
              disabled={closing}
              onChange={(event) => updateContent(event.target.value)}
              onKeyDown={(event) => {
                const mod = event.metaKey || event.ctrlKey;
                if (!mod || event.altKey) return;
                const key = event.key.toLowerCase();
                if (key === "z" && !event.shiftKey) {
                  if (undoStack.length > 0) {
                    event.preventDefault();
                    handleUndo();
                  }
                } else if ((key === "z" && event.shiftKey) || key === "y") {
                  if (redoStack.length > 0) {
                    event.preventDefault();
                    handleRedo();
                  }
                }
              }}
              onScroll={(event) => {
                if (highlightRef.current) {
                  highlightRef.current.scrollTop = event.currentTarget.scrollTop;
                  highlightRef.current.scrollLeft = event.currentTarget.scrollLeft;
                }
              }}
              placeholder="Write in Markdown — # headings, **bold**, - lists, `code`, > quotes…"
              aria-label="Entry content"
              className={`editor-textarea ${highlightedContent ? "has-highlights" : ""}`}
            />
          </div>
        </div>
      </div>

      <button type="button" className="editor-preview-backdrop" data-open={previewOpen} onClick={closePreview} tabIndex={-1} aria-hidden="true" />
      <aside id="entry-preview" className="editor-preview" data-open={previewOpen} aria-label="Markdown preview" aria-hidden={!previewOpen} inert={!previewOpen}>
        <div className="editor-preview-header">
          <div>
            <h2 className="editor-preview-heading">Preview</h2>
            <p className="editor-preview-caption">Markdown</p>
          </div>
          <button ref={previewCloseRef} type="button" className="editor-icon-button editor-preview-close" onClick={closePreview} aria-label="Close preview" title="Close preview"><X size={18} /></button>
        </div>
        <div className="editor-preview-content">
          <h3 className="editor-preview-title">{title || "Untitled entry"}</h3>
          <Markdown content={content} />
        </div>
      </aside>
      </div>

      {coverLightboxOpen && safeCoverImage && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-label="Full cover image"
          onClick={() => setCoverLightboxOpen(false)}
        >
          <button
            type="button"
            onClick={() => setCoverLightboxOpen(false)}
            className="absolute right-4 top-4 rounded-full bg-white/15 p-2 text-white transition hover:bg-white/25"
            aria-label="Close cover preview"
          >
            <X size={20} />
          </button>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            src={safeCoverImage}
            alt="Entry cover full size"
            className="max-h-[90vh] max-w-[92vw] rounded-xl object-contain shadow-2xl"
            onClick={(event) => event.stopPropagation()}
          />
        </div>
      )}

      {imageChooserOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 p-4 backdrop-blur-xs"
          role="dialog"
          aria-modal="true"
          aria-labelledby="insert-image-title"
          onClick={() => {
            setImageChooserOpen(false);
            setVaultPickerOpen(false);
          }}
        >
          <div
            className="pop-in ui-radius flex max-h-[82vh] w-full max-w-lg flex-col overflow-hidden bg-white p-5 shadow-2xl dark:bg-neutral-900"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="flex items-center justify-between gap-2">
              <h3 id="insert-image-title" className="text-base font-bold text-neutral-900 dark:text-white">
                {vaultPickerOpen ? "Choose from Vault Library" : "Insert inline image"}
              </h3>
              <button
                type="button"
                onClick={() => {
                  setImageChooserOpen(false);
                  setVaultPickerOpen(false);
                }}
                className="rounded-lg p-1 text-neutral-500 hover:bg-black/5 dark:text-neutral-400 dark:hover:bg-white/10"
                aria-label="Close image chooser"
              >
                <X size={18} />
              </button>
            </div>

            {!vaultPickerOpen ? (
              <div className="mt-4 flex flex-col gap-2.5">
                <button
                  type="button"
                  onClick={() => {
                    setImageChooserOpen(false);
                    inlineImageInputRef.current?.click();
                  }}
                  className="ui-radius flex items-center gap-3 border border-black/10 p-3.5 text-left transition hover:bg-black/5 dark:border-white/10 dark:hover:bg-white/10"
                >
                  <Upload size={18} className="shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" />
                  <div>
                    <div className="text-sm font-semibold text-neutral-900 dark:text-white">Upload from device</div>
                    <div className="text-xs text-neutral-500 dark:text-neutral-400">Upload a new PNG, JPEG, WebP, or GIF image.</div>
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => void openVaultLibraryPicker()}
                  className="ui-radius flex items-center gap-3 border border-black/10 p-3.5 text-left transition hover:bg-black/5 dark:border-white/10 dark:hover:bg-white/10"
                >
                  <FolderOpen size={18} className="shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" />
                  <div>
                    <div className="text-sm font-semibold text-neutral-900 dark:text-white">Choose from Vault Library</div>
                    <div className="text-xs text-neutral-500 dark:text-neutral-400">Reuse an already uploaded image with zero duplication.</div>
                  </div>
                </button>
              </div>
            ) : (
              <div className="mt-3 flex min-h-0 flex-1 flex-col gap-3">
                <div className="flex items-center justify-between text-xs text-neutral-500 dark:text-neutral-400">
                  <span>Tap an image to insert its reference into this entry.</span>
                  <button
                    type="button"
                    onClick={() => setVaultPickerOpen(false)}
                    className="font-semibold text-[#4F46E5] hover:underline dark:text-[#A5B4FC]"
                  >
                    Back
                  </button>
                </div>
                {vaultLoading ? (
                  <div className="flex items-center justify-center py-10 text-sm text-neutral-500">
                    <Loader2 size={18} className="mr-2 animate-spin" /> Loading stored images…
                  </div>
                ) : vaultError ? (
                  <p className="py-6 text-center text-sm text-red-500">{vaultError}</p>
                ) : vaultAssets.length === 0 ? (
                  <p className="py-8 text-center text-sm text-neutral-500 dark:text-neutral-400">
                    No stored images in your vault yet. Upload one from your device first.
                  </p>
                ) : (
                  <div className="grid grid-cols-2 gap-2.5 overflow-y-auto pr-1 sm:grid-cols-3">
                    {vaultAssets.map((asset) => (
                      <button
                        key={asset.id}
                        type="button"
                        onClick={() => handleSelectVaultAsset(asset)}
                        className="ui-radius group flex flex-col overflow-hidden border border-black/10 bg-neutral-50 text-left transition hover:border-[#4F46E5] dark:border-white/10 dark:bg-neutral-800 dark:hover:border-[#A5B4FC]"
                      >
                        <div className="h-24 w-full overflow-hidden bg-black/5 dark:bg-white/5">
                          {/* eslint-disable-next-line @next/next/no-img-element */}
                          <img
                            src={sanitizeSafeUrl(asset.url, { allowDataImage: true }) ?? ""}
                            alt={asset.fileName}
                            className="h-full w-full object-cover transition group-hover:scale-105"
                          />
                        </div>
                        <div className="p-2">
                          <div className="truncate text-xs font-medium text-neutral-900 dark:text-neutral-100">
                            {asset.fileName}
                          </div>
                          <div className="truncate text-[10px] text-neutral-500 dark:text-neutral-400">
                            {asset.usageLabel}
                          </div>
                        </div>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {pendingImport !== null && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4" role="dialog" aria-modal="true" aria-labelledby="import-title">
          <div className="pop-in ui-radius w-full max-w-md bg-white p-5 shadow-2xl dark:bg-neutral-800">
            <h3 id="import-title" className="text-base font-bold text-neutral-900 dark:text-white">Import “{pendingImportName}”?</h3>
            <p className="mt-2 text-sm text-neutral-500 dark:text-neutral-300">
              This entry already has content. Replace it entirely, or insert the file’s content at
              your cursor without removing what’s already here?
            </p>
            <div className="mt-4 flex flex-col gap-2">
              <button type="button" onClick={() => resolveImport("insert")} className="accent-bg ui-radius flex items-center justify-center gap-2 py-2 text-sm font-semibold text-white"><Check size={15} /> Insert / merge here (keep existing content)</button>
              <button type="button" onClick={() => resolveImport("replace")} className="ui-radius border border-red-300 py-2 text-sm font-semibold text-red-500 hover:bg-red-50 dark:border-red-500/40 dark:hover:bg-red-500/10">Replace entire entry content</button>
              <button type="button" onClick={() => resolveImport("cancel")} className="py-2 text-sm text-neutral-400 hover:text-neutral-600">Cancel</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
