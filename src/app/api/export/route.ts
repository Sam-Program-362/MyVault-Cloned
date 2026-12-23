import { readFile } from "node:fs/promises";
import path from "node:path";
import { NextResponse } from "next/server";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { ensureManualSortOrderSchema } from "@/db/ensureManualSortOrder";
import { ensureTagScopesSchema } from "@/db/ensureTagScopes";
import { entries, entryTags, mediaAssets, settings, spaces, tags } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import {
  IMAGES_PREFIX,
  MANIFEST_ENTRY,
  createZipArchive,
  rewriteMarkdownImageReferences,
  sanitizeArchiveFileName,
  type ZipWriteEntry,
} from "@/lib/hybridBackup";
import { MAX_IMAGE_BYTES, extractMarkdownImageUrls } from "@/lib/imageValidation";

export const dynamic = "force-dynamic";

const SINGLETON_ID = "singleton";
const LOCAL_UPLOAD_DIR = path.join(process.cwd(), "public", "uploads");

async function readStoredAssetBytes(asset: {
  url: string;
  pathname: string;
  provider: string;
}): Promise<Buffer | null> {
  if (asset.provider === "local") {
    const safeBase = path.basename(asset.pathname);
    if (!safeBase || safeBase !== asset.pathname || safeBase.includes("..")) return null;
    try {
      const data = await readFile(path.join(LOCAL_UPLOAD_DIR, safeBase));
      return data.length <= MAX_IMAGE_BYTES ? data : null;
    } catch {
      return null;
    }
  }

  // Only fetch URLs recorded in our own mediaAssets table (strictly avoids SSRF).
  if (asset.provider === "vercel-blob" && /^https:\/\//i.test(asset.url)) {
    try {
      const res = await fetch(asset.url, { cache: "no-store" });
      if (!res.ok) return null;
      const arr = await res.arrayBuffer();
      if (arr.byteLength > MAX_IMAGE_BYTES) return null;
      return Buffer.from(arr);
    } catch {
      return null;
    }
  }

  return null;
}

export async function GET(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await Promise.all([ensureTagScopesSchema(), ensureManualSortOrderSchema()]);
  const url = new URL(request.url);
  const format = url.searchParams.get("format")?.toLowerCase() === "zip" ? "zip" : "json";

  const [settingsRow] = await db.select().from(settings).where(eq(settings.id, SINGLETON_ID));
  const spaceRows = await db.select().from(spaces);
  const tagRows = await db.select().from(tags);
  const entryRows = await db.select().from(entries);
  const joinRows = await db.select().from(entryTags);

  const tagById = new Map(tagRows.map((t) => [t.id, t]));
  const tagsByEntry = new Map<string, typeof tagRows>();
  for (const join of joinRows) {
    const tag = tagById.get(join.tagId);
    if (!tag) continue;
    const list = tagsByEntry.get(join.entryId) ?? [];
    list.push(tag);
    tagsByEntry.set(join.entryId, list);
  }

  const basePayload = {
    version: 2 as const,
    exportedAt: new Date().toISOString(),
    settings: settingsRow ?? null,
    spaces: spaceRows,
    tags: tagRows,
    entries: entryRows.map((entry) => ({
      ...entry,
      tags: tagsByEntry.get(entry.id) ?? [],
    })),
  };

  if (format === "json") {
    return NextResponse.json(basePayload, {
      headers: {
        "Content-Disposition": `attachment; filename="myvault-export-${Date.now()}.json"`,
      },
    });
  }

  // Full Backup (.zip): bundle all referenced tracked media assets under images/<fileName>
  // and rewrite references inside manifest.json for cross-platform Android <-> Web portability.
  const referencedUrls = new Set<string>();
  if (settingsRow?.wallpaperUrl) referencedUrls.add(settingsRow.wallpaperUrl);
  for (const entry of entryRows) {
    if (entry.coverImage) referencedUrls.add(entry.coverImage);
    for (const inlineUrl of extractMarkdownImageUrls(entry.content)) {
      referencedUrls.add(inlineUrl);
    }
  }

  const assetRows = referencedUrls.size > 0 ? await db.select().from(mediaAssets) : [];
  const assetByUrl = new Map(assetRows.map((a) => [a.url, a]));

  const urlToArchivePath = new Map<string, string>();
  const usedArchiveNames = new Set<string>();
  const zipEntries: ZipWriteEntry[] = [];

  for (const refUrl of referencedUrls) {
    const asset = assetByUrl.get(refUrl);
    if (!asset) continue;
    const bytes = await readStoredAssetBytes(asset);
    if (!bytes) continue;

    const baseName = sanitizeArchiveFileName(asset.pathname || refUrl);
    let candidate = `${IMAGES_PREFIX}${baseName}`;
    let suffix = 1;
    while (usedArchiveNames.has(candidate)) {
      const dot = baseName.lastIndexOf(".");
      const stem = dot > 0 ? baseName.slice(0, dot) : baseName;
      const ext = dot > 0 ? baseName.slice(dot) : "";
      candidate = `${IMAGES_PREFIX}${stem}_${suffix++}${ext}`;
    }
    usedArchiveNames.add(candidate);
    urlToArchivePath.set(refUrl, candidate);
    zipEntries.push({ name: candidate, data: bytes, compress: false });
  }

  const rewrittenPayload = {
    ...basePayload,
    settings: basePayload.settings
      ? {
          ...basePayload.settings,
          wallpaperUrl: basePayload.settings.wallpaperUrl
            ? (urlToArchivePath.get(basePayload.settings.wallpaperUrl) ?? basePayload.settings.wallpaperUrl)
            : null,
        }
      : null,
    entries: basePayload.entries.map((entry) => ({
      ...entry,
      coverImage: entry.coverImage
        ? (urlToArchivePath.get(entry.coverImage) ?? entry.coverImage)
        : null,
      content: rewriteMarkdownImageReferences(entry.content, urlToArchivePath),
    })),
  };

  const manifestBytes = Buffer.from(JSON.stringify(rewrittenPayload, null, 2), "utf8");
  const zipBuffer = createZipArchive([
    { name: MANIFEST_ENTRY, data: manifestBytes, compress: true },
    ...zipEntries.sort((a, b) => a.name.localeCompare(b.name)),
  ]);

  return new NextResponse(new Uint8Array(zipBuffer), {
    status: 200,
    headers: {
      "Content-Type": "application/zip",
      "Content-Disposition": `attachment; filename="myvault-backup-${Date.now()}.zip"`,
      "Cache-Control": "no-store",
    },
  });
}
