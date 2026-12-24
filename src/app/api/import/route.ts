import { NextResponse } from "next/server";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { ensureManualSortOrderSchema } from "@/db/ensureManualSortOrder";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { ensureTagScopesSchema } from "@/db/ensureTagScopes";
import { entries, entryTags, mediaAssets, settings, spaces, tags } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import {
  isZipHeader,
  readZipArchive,
  rewriteMarkdownImageReferences,
} from "@/lib/hybridBackup";
import { MAX_IMAGE_BYTES, detectImageType } from "@/lib/imageValidation";
import { sanitizeHexColor, sanitizeSafeUrl, sanitizeSpaceIcon } from "@/lib/security";
import { deleteImageAsset, resolveStoredAssetUrl, uploadImageAsset } from "@/lib/storage";
import { normalizeDisplayName, normalizeTagKey, tagScopeKey } from "@/lib/tagIdentity";

export const dynamic = "force-dynamic";

const SINGLETON_ID = "singleton";
const MAX_UPLOAD_BACKUP_BYTES = 100 * 1024 * 1024; // 100 MB safety cap

interface ImportTag {
  id?: string;
  name: string;
  color?: string;
  textColor?: string;
  reusable?: boolean;
  spaceId?: string | null;
}

interface ImportSpace {
  id?: string;
  name: string;
  description?: string | null;
  icon?: string;
  color?: string;
  sortOrder?: number;
}

interface ImportEntry {
  id?: string;
  spaceId?: string;
  title?: string;
  content?: string;
  coverImage?: string | null;
  pinned?: boolean;
  sortOrder?: number;
  tags?: ImportTag[];
}

interface ImportPayload {
  settings?: Record<string, unknown> | null;
  spaces?: ImportSpace[];
  tags?: ImportTag[];
  entries?: ImportEntry[];
  applySettings?: boolean;
}

function remapSingleImageUrl(
  rawUrl: string | null | undefined,
  replacements: Map<string, string>,
): string | null {
  if (!rawUrl || typeof rawUrl !== "string") return null;
  const trimmed = rawUrl.trim();
  const mapped = replacements.get(trimmed);
  if (mapped) return mapped;
  return sanitizeSafeUrl(trimmed, { allowDataImage: true });
}

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await Promise.all([ensureTagScopesSchema(), ensureManualSortOrderSchema(), ensureMediaAssetsTable()]);

  let body: ImportPayload;
  let applySettings = false;
  let format: "json" | "zip" = "json";
  let imagesRestored = 0;
  const imageUrlMap = new Map<string, string>();

  const contentType = request.headers.get("content-type") ?? "";

  if (contentType.includes("multipart/form-data")) {
    let formData: FormData;
    try {
      formData = await request.formData();
    } catch {
      return NextResponse.json({ error: "Invalid multipart backup upload" }, { status: 400 });
    }

    const file = formData.get("file");
    if (!(file instanceof File)) {
      return NextResponse.json({ error: "Backup file is required" }, { status: 400 });
    }
    if (file.size > MAX_UPLOAD_BACKUP_BYTES) {
      return NextResponse.json({ error: "Backup file exceeds 100 MB limit" }, { status: 413 });
    }

    applySettings = String(formData.get("applySettings") ?? "false") === "true";
    const buffer = Buffer.from(await file.arrayBuffer());

    if (isZipHeader(buffer)) {
      format = "zip";
      let zipData;
      try {
        zipData = readZipArchive(buffer);
      } catch (err) {
        return NextResponse.json(
          { error: err instanceof Error ? err.message : "Invalid ZIP backup archive" },
          { status: 400 },
        );
      }

      try {
        body = JSON.parse(zipData.manifestJson) as ImportPayload;
      } catch {
        return NextResponse.json({ error: "Backup ZIP contains invalid manifest.json" }, { status: 400 });
      }

      // Restore embedded images into active storage with strict magic-byte validation.
      for (const [archivePath, imgBytes] of zipData.images.entries()) {
        if (imgBytes.length > MAX_IMAGE_BYTES) continue;
        const detected = detectImageType(imgBytes);
        if (!detected) continue;
        const assetId = crypto.randomUUID();
        const stored = await uploadImageAsset(imgBytes, detected);
        const publicUrl = resolveStoredAssetUrl(assetId, stored);
        try {
          await db.insert(mediaAssets).values({
            id: assetId,
            url: publicUrl,
            pathname: stored.pathname,
            provider: stored.provider,
            mimeType: detected.mime,
            sizeBytes: imgBytes.length,
          });
        } catch (err) {
          await deleteImageAsset(stored).catch(() => {});
          throw err;
        }
        imageUrlMap.set(archivePath, publicUrl);
        imagesRestored += 1;
      }
    } else {
      format = "json";
      try {
        body = JSON.parse(buffer.toString("utf8")) as ImportPayload;
      } catch {
        return NextResponse.json({ error: "Invalid JSON backup file" }, { status: 400 });
      }
    }
  } else {
    try {
      body = (await request.json()) as ImportPayload;
      applySettings = Boolean(body?.applySettings);
    } catch {
      return NextResponse.json({ error: "Invalid JSON file" }, { status: 400 });
    }
  }

  if (!body || typeof body !== "object") {
    return NextResponse.json({ error: "Invalid import payload" }, { status: 400 });
  }

  const summary = {
    spacesAdded: 0,
    tagsAdded: 0,
    entriesAdded: 0,
    imagesRestored,
    settingsApplied: false,
    format,
  };

  // 1. Spaces first so local tag `spaceId` references can be remapped cleanly.
  const existingSpaces = await db.select().from(spaces);
  const spaceIdMap = new Map<string, string>();
  const spaceNameToId = new Map(existingSpaces.map((s) => [s.name.toLowerCase(), s.id]));
  const maxOrder = existingSpaces.reduce((max, s) => Math.max(max, s.sortOrder), -1);
  let nextOrder = maxOrder + 1;

  const orderedSpaces = [...(body.spaces ?? [])].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  for (const space of orderedSpaces) {
    if (!space?.name) continue;
    const key = space.name.toLowerCase();
    let targetId = spaceNameToId.get(key);
    if (!targetId) {
      targetId = crypto.randomUUID();
      await db.insert(spaces).values({
        id: targetId,
        name: space.name,
        description: space.description ?? null,
        icon: sanitizeSpaceIcon(space.icon, "📁"),
        color: sanitizeHexColor(space.color, "#6366f1"),
        sortOrder: nextOrder++,
      });
      spaceNameToId.set(key, targetId);
      summary.spacesAdded += 1;
    }
    if (space.id) spaceIdMap.set(space.id, targetId);
  }

  // 2. Tags: match by (scopeKey, normalizedKey) using Approved Tag Identity Policy.
  const existingTags = await db.select().from(tags);
  const tagIdMap = new Map<string, string>();
  const tagScopeCompositeToId = new Map(
    existingTags.map((t) => [`${tagScopeKey(t.spaceId)}::${t.normalizedKey}`, t.id]),
  );

  const allImportedTags = [
    ...(body.tags ?? []),
    ...(body.entries ?? []).flatMap((e) => e.tags ?? []),
  ];

  for (const tag of allImportedTags) {
    if (!tag?.name) continue;
    const displayName = normalizeDisplayName(tag.name);
    const normalizedKey = normalizeTagKey(displayName);
    if (!displayName || !normalizedKey) continue;

    // Map local spaceId to target space; fall back to Global if space not found.
    const mappedSpaceId = tag.spaceId ? (spaceIdMap.get(tag.spaceId) ?? null) : null;
    const scopeKey = tagScopeKey(mappedSpaceId);
    const composite = `${scopeKey}::${normalizedKey}`;

    let targetId = tagScopeCompositeToId.get(composite);
    if (!targetId) {
      targetId = crypto.randomUUID();
      await db.insert(tags).values({
        id: targetId,
        name: displayName,
        color: sanitizeHexColor(tag.color, "#6366f1"),
        textColor: sanitizeHexColor(tag.textColor, "#ffffff"),
        reusable: tag.reusable === undefined ? true : Boolean(tag.reusable),
        spaceId: mappedSpaceId,
        normalizedKey,
        scopeKey,
      });
      tagScopeCompositeToId.set(composite, targetId);
      summary.tagsAdded += 1;
    }
    if (tag.id) tagIdMap.set(tag.id, targetId);
    tagIdMap.set(composite, targetId);
    tagIdMap.set(normalizedKey, targetId);
  }

  // 3. Entries: always inserted as new records so nothing existing is overwritten.
  let fallbackSpaceId: string | null = null;
  for (const entry of body.entries ?? []) {
    let targetSpaceId = entry.spaceId ? spaceIdMap.get(entry.spaceId) : undefined;
    if (!targetSpaceId) {
      if (!fallbackSpaceId) {
        const [existingFallback] = await db.select().from(spaces).limit(1);
        if (existingFallback) {
          fallbackSpaceId = existingFallback.id;
        } else {
          fallbackSpaceId = crypto.randomUUID();
          await db.insert(spaces).values({
            id: fallbackSpaceId,
            name: "Imported",
            icon: "📥",
            color: "#6366f1",
            sortOrder: nextOrder++,
          });
          summary.spacesAdded += 1;
        }
      }
      targetSpaceId = fallbackSpaceId;
    }

    const newEntryId = crypto.randomUUID();
    const rewrittenContent = rewriteMarkdownImageReferences(entry.content ?? "", imageUrlMap);
    const rewrittenCover = remapSingleImageUrl(entry.coverImage, imageUrlMap);

    await db.insert(entries).values({
      id: newEntryId,
      spaceId: targetSpaceId,
      title: entry.title?.trim() || "Untitled entry",
      content: rewrittenContent,
      coverImage: rewrittenCover,
      pinned: Boolean(entry.pinned),
      sortOrder: typeof entry.sortOrder === "number" ? entry.sortOrder : 0,
    });
    summary.entriesAdded += 1;

    const entryTagIds = new Set<string>();
    for (const tag of entry.tags ?? []) {
      const normalizedKey = normalizeTagKey(tag.name ?? "");
      const mappedSpace = tag.spaceId ? (spaceIdMap.get(tag.spaceId) ?? null) : null;
      const composite = `${tagScopeKey(mappedSpace)}::${normalizedKey}`;
      const mapped =
        (tag.id && tagIdMap.get(tag.id)) ||
        tagIdMap.get(composite) ||
        tagIdMap.get(normalizedKey);
      if (mapped) entryTagIds.add(mapped);
    }
    if (entryTagIds.size > 0) {
      await db
        .insert(entryTags)
        .values([...entryTagIds].map((tagId) => ({ entryId: newEntryId, tagId })));
    }
  }

  // 4. Settings: only applied if explicitly requested.
  if (applySettings && body.settings) {
    const allowed: Record<string, unknown> = {};
    for (const field of [
      "appName",
      "accent",
      "mode",
      "fontSize",
      "radius",
      "wallpaperUrl",
      "wallpaperEnabled",
      "wallpaperOpacity",
      "wallpaperBlur",
    ] as const) {
      if (field in body.settings) allowed[field] = body.settings[field];
    }
    if ("accent" in allowed) {
      allowed.accent = sanitizeHexColor(
        typeof allowed.accent === "string" ? allowed.accent : null,
        "#6366f1",
      );
    }
    if ("wallpaperUrl" in allowed) {
      allowed.wallpaperUrl = remapSingleImageUrl(
        typeof allowed.wallpaperUrl === "string" ? allowed.wallpaperUrl : null,
        imageUrlMap,
      );
    }
    await db
      .update(settings)
      .set({ ...allowed, updatedAt: new Date() })
      .where(eq(settings.id, SINGLETON_ID));
    summary.settingsApplied = true;
  }

  return NextResponse.json({ ok: true, summary });
}
