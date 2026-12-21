import crypto from "node:crypto";
import { mkdir, unlink, writeFile } from "node:fs/promises";
import path from "node:path";
import { del, put } from "@vercel/blob";
import type { DetectedImageType } from "./imageValidation";

export type StorageProvider = "vercel-blob" | "local";

const LOCAL_UPLOAD_DIR = path.join(process.cwd(), "public", "uploads");

export function getStorageProvider(): StorageProvider {
  return process.env.BLOB_READ_WRITE_TOKEN?.trim() ? "vercel-blob" : "local";
}

export interface StoredAssetResult {
  url: string;
  pathname: string;
  provider: StorageProvider;
}

export async function uploadImageAsset(
  buffer: Buffer,
  detected: DetectedImageType,
): Promise<StoredAssetResult> {
  const fileName = `${crypto.randomUUID()}.${detected.ext}`;

  if (getStorageProvider() === "vercel-blob") {
    const pathname = `myvault/${fileName}`;
    const blob = await put(pathname, buffer, {
      access: "public",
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

export async function deleteImageAsset(asset: {
  url: string;
  pathname: string;
  provider: string;
}): Promise<void> {
  if (asset.provider === "vercel-blob") {
    if (!process.env.BLOB_READ_WRITE_TOKEN?.trim()) {
      throw new Error("BLOB_READ_WRITE_TOKEN is required to delete Blob assets");
    }
    await del(asset.url);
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
