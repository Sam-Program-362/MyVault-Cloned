import { NextResponse } from "next/server";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { entries, mediaAssets, settings, spaces } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { extractMarkdownImageUrls } from "@/lib/imageValidation";
import { getStorageProvider } from "@/lib/storage";
import type { MediaUsageRef, StoredMediaAsset } from "@/lib/types";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await ensureMediaAssetsTable();

  const [assets, entryRows, spaceRows, settingRows] = await Promise.all([
    db.select().from(mediaAssets),
    db
      .select({
        id: entries.id,
        spaceId: entries.spaceId,
        title: entries.title,
        coverImage: entries.coverImage,
        content: entries.content,
      })
      .from(entries),
    db.select({ id: spaces.id, name: spaces.name }).from(spaces),
    db.select({ wallpaperUrl: settings.wallpaperUrl }).from(settings),
  ]);

  const spaceNameById = new Map(spaceRows.map((s) => [s.id, s.name]));
  const wallpaperUrls = new Set(
    settingRows.map((r) => r.wallpaperUrl).filter((u): u is string => Boolean(u)),
  );

  // Precompute inline URLs once per entry (O(E)).
  const entryInlineUrls = new Map<string, Set<string>>();
  for (const row of entryRows) {
    entryInlineUrls.set(row.id, new Set(extractMarkdownImageUrls(row.content)));
  }

  let totalBytes = 0;
  let inUseBytes = 0;
  let unusedBytes = 0;
  let inUseCount = 0;
  let unusedCount = 0;

  const items: StoredMediaAsset[] = assets
    .map((asset) => {
      const usedAsWallpaper = wallpaperUrls.has(asset.url);
      const usages: MediaUsageRef[] = [];

      for (const row of entryRows) {
        const isCover = row.coverImage === asset.url;
        const isInline = entryInlineUrls.get(row.id)?.has(asset.url) ?? false;
        if (!isCover && !isInline) continue;
        usages.push({
          entryId: row.id,
          entryTitle: row.title?.trim() || "Untitled entry",
          spaceId: row.spaceId,
          spaceName: spaceNameById.get(row.spaceId) || "Vault",
          isCover,
          isInline,
          roleLabel: isCover && isInline ? "Cover & inline" : isCover ? "Cover" : "Inline",
        });
      }

      usages.sort((a, b) => a.entryTitle.localeCompare(b.entryTitle));
      const inUse = usedAsWallpaper || usages.length > 0;

      let usageLabel = "Unused";
      if (inUse) {
        if (usedAsWallpaper && usages.length === 0) {
          usageLabel = "Wallpaper";
        } else if (usedAsWallpaper) {
          usageLabel = `Wallpaper · ${usages.length} ${usages.length === 1 ? "entry" : "entries"}`;
        } else if (usages.length === 1) {
          const only = usages[0];
          usageLabel =
            only.isCover && only.isInline ? "Cover & note" : only.isCover ? "Cover" : "In note";
        } else {
          usageLabel = `Used in ${usages.length} entries`;
        }
      }

      totalBytes += asset.sizeBytes;
      if (inUse) {
        inUseBytes += asset.sizeBytes;
        inUseCount += 1;
      } else {
        unusedBytes += asset.sizeBytes;
        unusedCount += 1;
      }

      const fileName = asset.pathname.split("/").pop() || asset.pathname;

      return {
        id: asset.id,
        url: asset.url,
        pathname: asset.pathname,
        fileName,
        mimeType: asset.mimeType,
        sizeBytes: asset.sizeBytes,
        createdAt: asset.createdAt.toISOString(),
        inUse,
        usageLabel,
        usedAsWallpaper,
        usages,
      };
    })
    .sort((a, b) => {
      if (a.inUse !== b.inUse) return a.inUse ? 1 : -1;
      return b.createdAt.localeCompare(a.createdAt);
    });

  return NextResponse.json({
    provider: getStorageProvider(),
    totalBytes,
    inUseBytes,
    unusedBytes,
    totalCount: assets.length,
    inUseCount,
    unusedCount,
    items,
  });
}
