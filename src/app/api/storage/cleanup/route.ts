import { inArray } from "drizzle-orm";
import { NextResponse } from "next/server";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { entries, mediaAssets, settings } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { extractMarkdownImageUrls } from "@/lib/imageValidation";
import { deleteImageAsset } from "@/lib/storage";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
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

  const unused = assets.filter((asset) => !referencedUrls.has(asset.url));
  if (unused.length === 0) {
    return NextResponse.json({ ok: true, deletedCount: 0, reclaimedBytes: 0 });
  }

  const deletedIds: string[] = [];
  let reclaimedBytes = 0;

  for (const asset of unused) {
    try {
      await deleteImageAsset(asset);
      deletedIds.push(asset.id);
      reclaimedBytes += asset.sizeBytes;
    } catch {
      // Skip assets that fail to delete remotely so DB stays consistent.
    }
  }

  if (deletedIds.length > 0) {
    await db.delete(mediaAssets).where(inArray(mediaAssets.id, deletedIds));
  }

  return NextResponse.json({
    ok: true,
    deletedCount: deletedIds.length,
    reclaimedBytes,
  });
}
