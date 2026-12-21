import { NextResponse } from "next/server";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { entries, mediaAssets, settings } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { extractMarkdownImageUrls } from "@/lib/imageValidation";
import { getStorageProvider } from "@/lib/storage";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await ensureMediaAssetsTable();

  const [assets, entryRows, settingRows] = await Promise.all([
    db.select().from(mediaAssets),
    db.select({ coverImage: entries.coverImage, content: entries.content }).from(entries),
    db.select({ wallpaperUrl: settings.wallpaperUrl }).from(settings),
  ]);

  const referencedUrls = new Set<string>();
  for (const row of entryRows) {
    if (row.coverImage) referencedUrls.add(row.coverImage);
    for (const url of extractMarkdownImageUrls(row.content)) {
      referencedUrls.add(url);
    }
  }
  for (const row of settingRows) {
    if (row.wallpaperUrl) referencedUrls.add(row.wallpaperUrl);
  }

  let totalBytes = 0;
  let inUseBytes = 0;
  let unusedBytes = 0;
  let inUseCount = 0;
  let unusedCount = 0;

  for (const asset of assets) {
    totalBytes += asset.sizeBytes;
    if (referencedUrls.has(asset.url)) {
      inUseBytes += asset.sizeBytes;
      inUseCount += 1;
    } else {
      unusedBytes += asset.sizeBytes;
      unusedCount += 1;
    }
  }

  return NextResponse.json({
    provider: getStorageProvider(),
    totalBytes,
    inUseBytes,
    unusedBytes,
    totalCount: assets.length,
    inUseCount,
    unusedCount,
  });
}
