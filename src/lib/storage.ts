import crypto from "node:crypto";
import { mkdir, readFile, unlink, writeFile } from "node:fs/promises";
import path from "node:path";
import { del, get, put, type GetBlobResult } from "@vercel/blob";
import type { DetectedImageType } from "./imageValidation";

export type StorageProvider = "vercel-blob" | "local";
export type BlobAccessMode = "private" | "public";

const LOCAL_UPLOAD_DIR = path.join(process.cwd(), "public", "uploads");

export function getStorageProvider(): StorageProvider {
  return process.env.BLOB_READ_WRITE_TOKEN?.trim() ? "vercel-blob" : "local";
}

export function getBlobAccessMode(): BlobAccessMode {
  return process.env.BLOB_ACCESS?.trim().toLowerCase() === "public" ? "public" : "private";
}

export function buildMediaFileUrl(assetId: string): string {
  return `/api/media/${assetId}/file`;
}

export interface StoredAssetResult {
  url: string;
  pathname: string;
  provider: StorageProvider;
}

export function resolveStoredAssetUrl(assetId: string, stored: StoredAssetResult): string {
  if (stored.provider === "vercel-blob" && getBlobAccessMode() === "private") {
    return buildMediaFileUrl(assetId);
  }
  return stored.url;
}

export async function uploadImageAsset(
  buffer: Buffer,
  detected: DetectedImageType,
): Promise<StoredAssetResult> {
  const fileName = `${crypto.randomUUID()}.${detected.ext}`;

  if (getStorageProvider() === "vercel-blob") {
    const pathname = `myvault/${fileName}`;
    const blob = await put(pathname, buffer, {
      access: getBlobAccessMode(),
      contentType: detected.mime,
      addRandomSuffix: false,
    });
    return {
      url: blob.url,
      pathname: blob.pathname,
      provider: "vercel-blob",
    };
  }

  await mkdir(LOCAL_UPLOAD_DIR, { recursive: true });
  await writeFile(path.join(LOCAL_UPLOAD_DIR, fileName), buffer);
  return {
    url: `/uploads/${fileName}`,
    pathname: fileName,
    provider: "local",
  };
}

export async function readLocalImageAsset(pathname: string): Promise<Buffer | null> {
  const safeBase = path.basename(pathname);
  if (!safeBase || safeBase !== pathname || safeBase.includes("..")) return null;
  try {
    return await readFile(path.join(LOCAL_UPLOAD_DIR, safeBase));
  } catch {
    return null;
  }
}

export async function getBlobImageStream(
  pathnameOrUrl: string,
  ifNoneMatch?: string,
): Promise<GetBlobResult | null> {
  if (!process.env.BLOB_READ_WRITE_TOKEN?.trim()) {
    throw new Error("BLOB_READ_WRITE_TOKEN is required to read Blob assets");
  }
  return get(pathnameOrUrl, {
    access: getBlobAccessMode(),
    useCache: true,
    ifNoneMatch,
  });
}

export async function readImageAssetBytes(
  asset: {
    url: string;
    pathname: string;
    provider: string;
  },
  maxBytes: number,
): Promise<Buffer | null> {
  if (asset.provider === "local") {
    const data = await readLocalImageAsset(asset.pathname);
    return data && data.length <= maxBytes ? data : null;
  }

  if (asset.provider === "vercel-blob") {
    const target = asset.pathname || asset.url;
    if (!target) return null;
    try {
      const result = await getBlobImageStream(target);
      if (!result || result.statusCode !== 200 || !result.stream) return null;
      const reader = result.stream.getReader();
      const chunks: Buffer[] = [];
      let total = 0;
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        if (!value) continue;
        total += value.byteLength;
        if (total > maxBytes) {
          await reader.cancel().catch(() => {});
          return null;
        }
        chunks.push(Buffer.from(value));
      }
      return Buffer.concat(chunks, total);
    } catch {
      return null;
    }
  }

  return null;
}

export async function deleteImageAsset(asset: {
  url: string;
  pathname: string;
  provider: string;
}): Promise<void> {
  if (asset.provider === "vercel-blob") {
    if (!process.env.BLOB_READ_WRITE_TOKEN?.trim()) {
      throw new Error("BLOB_READ_WRITE_TOKEN is required to delete Blob assets");
    }
    const target = asset.pathname || asset.url;
    if (target) {
      await del(target);
    }
    return;
  }

  // Strictly confine local deletions inside public/uploads/ (prevent path traversal).
  const safeBase = path.basename(asset.pathname);
  if (!safeBase || safeBase !== asset.pathname || safeBase.includes("..")) return;
  const fullPath = path.join(LOCAL_UPLOAD_DIR, safeBase);
  try {
    await unlink(fullPath);
  } catch (err) {
    if ((err as NodeJS.ErrnoException)?.code !== "ENOENT") throw err;
  }
}
