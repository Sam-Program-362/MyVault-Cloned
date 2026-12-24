import type { AppSettings, Entry, ExportPayload, Space, StorageSummary, Tag } from "./types";

const CLIENT_COMPRESS_THRESHOLD_BYTES = 3.5 * 1024 * 1024;
const CLIENT_HARD_UPLOAD_LIMIT_BYTES = 4.2 * 1024 * 1024;
const COMPRESSIBLE_MIME_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);

async function compressImageFile(file: File, maxDimension: number, quality: number): Promise<File | null> {
  if (typeof window === "undefined" || typeof document === "undefined") return null;
  if (typeof createImageBitmap !== "function") return null;

  let bitmap: ImageBitmap | null = null;
  try {
    bitmap = await createImageBitmap(file);
    const scale = Math.min(1, maxDimension / Math.max(bitmap.width, bitmap.height));
    const width = Math.max(1, Math.round(bitmap.width * scale));
    const height = Math.max(1, Math.round(bitmap.height * scale));

    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext("2d");
    if (!ctx) return null;
    ctx.drawImage(bitmap, 0, 0, width, height);

    const outputMime = file.type === "image/png" ? "image/webp" : "image/jpeg";
    const blob = await new Promise<Blob | null>((resolve) =>
      canvas.toBlob(resolve, outputMime, quality),
    );
    if (!blob) return null;

    const ext = outputMime === "image/webp" ? "webp" : "jpg";
    const baseName = file.name.replace(/\.[^.]+$/, "") || "image";
    return new File([blob], `${baseName}.${ext}`, { type: outputMime });
  } catch {
    return null;
  } finally {
    bitmap?.close();
  }
}

async function prepareImageForUpload(file: File): Promise<File> {
  if (file.size <= CLIENT_COMPRESS_THRESHOLD_BYTES) return file;

  if (COMPRESSIBLE_MIME_TYPES.has(file.type)) {
    const firstPass = await compressImageFile(file, 2048, 0.85);
    if (firstPass && firstPass.size <= CLIENT_HARD_UPLOAD_LIMIT_BYTES) {
      return firstPass;
    }
    const secondPass = await compressImageFile(file, 1600, 0.72);
    if (secondPass && secondPass.size <= CLIENT_HARD_UPLOAD_LIMIT_BYTES) {
      return secondPass;
    }
  }

  if (file.size > CLIENT_HARD_UPLOAD_LIMIT_BYTES) {
    throw new Error("Image is too large for upload (max 4 MB). Please choose a smaller image.");
  }

  return file;
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, {
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers ?? {}) },
  });
  if (!res.ok) {
    const body = await res.json().catch(() => ({ error: res.statusText }));
    throw new Error(body.error || "Request failed");
  }
  return res.json();
}

export const api = {
  settings: {
    get: () => request<AppSettings>("/api/settings"),
    update: (patch: Partial<AppSettings>) =>
      request<AppSettings>("/api/settings", { method: "PATCH", body: JSON.stringify(patch) }),
  },
  spaces: {
    list: () => request<Space[]>("/api/spaces"),
    create: (data: Partial<Space>) =>
      request<Space>("/api/spaces", { method: "POST", body: JSON.stringify(data) }),
    update: (id: string, patch: Partial<Space>) =>
      request<Space>(`/api/spaces/${id}`, { method: "PATCH", body: JSON.stringify(patch) }),
    remove: (id: string) => request<{ ok: true }>(`/api/spaces/${id}`, { method: "DELETE" }),
    reorder: (orderedIds: string[]) =>
      request<{ ok: true }>("/api/spaces/reorder", { method: "POST", body: JSON.stringify({ orderedIds }) }),
  },
  tags: {
    list: (spaceId?: string) => request<Tag[]>(spaceId ? `/api/tags?spaceId=${encodeURIComponent(spaceId)}` : "/api/tags"),
    create: (data: { name: string; color?: string; textColor?: string; reusable?: boolean; spaceId?: string | null }) =>
      request<Tag>("/api/tags", { method: "POST", body: JSON.stringify(data) }),
    update: (id: string, patch: Partial<Tag>) =>
      request<Tag>(`/api/tags/${id}`, { method: "PATCH", body: JSON.stringify(patch) }),
    remove: (id: string) => request<{ ok: true }>(`/api/tags/${id}`, { method: "DELETE" }),
  },
  entries: {
    list: (params: { spaceId?: string; q?: string; tagId?: string } = {}) => {
      const search = new URLSearchParams();
      if (params.spaceId) search.set("spaceId", params.spaceId);
      if (params.q) search.set("q", params.q);
      if (params.tagId) search.set("tagId", params.tagId);
      const qs = search.toString();
      return request<Entry[]>(`/api/entries${qs ? `?${qs}` : ""}`);
    },
    get: (id: string) => request<Entry>(`/api/entries/${id}`),
    create: (data: Partial<Entry> & { spaceId: string; tagIds?: string[] }) =>
      request<Entry>("/api/entries", { method: "POST", body: JSON.stringify(data) }),
    update: (id: string, patch: Partial<Entry> & { tagIds?: string[] }) =>
      request<Entry>(`/api/entries/${id}`, { method: "PATCH", body: JSON.stringify(patch) }),
    remove: (id: string) => request<{ ok: true }>(`/api/entries/${id}`, { method: "DELETE" }),
    reorder: (spaceId: string, pinned: boolean, orderedIds: string[]) =>
      request<{ ok: true }>("/api/entries/reorder", {
        method: "POST",
        body: JSON.stringify({ spaceId, pinned, orderedIds }),
      }),
  },
  upload: async (file: File): Promise<{ url: string }> => {
    const uploadFile = await prepareImageForUpload(file);
    const formData = new FormData();
    formData.append("file", uploadFile);
    const res = await fetch("/api/upload", { method: "POST", body: formData });
    if (!res.ok) {
      if (res.status === 413) {
        throw new Error("Image is too large for upload (max 4 MB). Please choose a smaller image.");
      }
      const body = await res.json().catch(() => ({ error: res.statusText }));
      throw new Error(body.error || "Upload failed");
    }
    return res.json();
  },
  storage: {
    get: () => request<StorageSummary>("/api/storage"),
    cleanup: () => request<{ ok: true; deletedCount: number; reclaimedBytes: number }>("/api/storage/cleanup", { method: "POST" }),
    remove: (id: string) => request<{ ok: true; id: string }>(`/api/storage/${id}`, { method: "DELETE" }),
  },
  export: () => request<ExportPayload>("/api/export"),
  exportZip: async (): Promise<Blob> => {
    const res = await fetch("/api/export?format=zip", { cache: "no-store" });
    if (!res.ok) {
      const body = await res.json().catch(() => ({ error: res.statusText }));
      throw new Error(body.error || "ZIP export failed");
    }
    return res.blob();
  },
  import: (payload: unknown, applySettings: boolean) =>
    request<{ ok: true; summary: Record<string, number | boolean | string> }>("/api/import", {
      method: "POST",
      body: JSON.stringify({ ...(payload as object), applySettings }),
    }),
  importFile: async (
    file: File,
    applySettings: boolean,
  ): Promise<{
    ok: true;
    summary: {
      spacesAdded: number;
      tagsAdded: number;
      entriesAdded: number;
      imagesRestored: number;
      settingsApplied: boolean;
      format: "json" | "zip";
    };
  }> => {
    const formData = new FormData();
    formData.append("file", file);
    formData.append("applySettings", String(applySettings));
    const res = await fetch("/api/import", { method: "POST", body: formData });
    if (!res.ok) {
      const body = await res.json().catch(() => ({ error: res.statusText }));
      throw new Error(body.error || "Backup import failed");
    }
    return res.json();
  },
};
