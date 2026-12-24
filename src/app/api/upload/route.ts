import crypto from "node:crypto";
import { NextResponse } from "next/server";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { mediaAssets } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { detectImageType, MAX_IMAGE_BYTES } from "@/lib/imageValidation";
import { deleteImageAsset, resolveStoredAssetUrl, uploadImageAsset } from "@/lib/storage";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  let formData: FormData;
  try {
    formData = await request.formData();
  } catch {
    return NextResponse.json({ error: "Invalid multipart upload request" }, { status: 400 });
  }

  const file = formData.get("file");

  if (!(file instanceof File)) {
    return NextResponse.json({ error: "No file provided" }, { status: 400 });
  }

  if (file.size === 0) {
    return NextResponse.json({ error: "File is empty" }, { status: 400 });
  }

  if (file.size > MAX_IMAGE_BYTES) {
    return NextResponse.json({ error: "File too large (max 8 MB)" }, { status: 413 });
  }

  const buffer = Buffer.from(await file.arrayBuffer());
  const detected = detectImageType(buffer);
  if (!detected) {
    return NextResponse.json(
      { error: "Unsupported image format. Only PNG, JPEG, WebP, and GIF images are allowed." },
      { status: 400 },
    );
  }

  await ensureMediaAssetsTable();

  const assetId = crypto.randomUUID();
  let stored;
  try {
    stored = await uploadImageAsset(buffer, detected);
  } catch {
    return NextResponse.json(
      { error: "Failed to store uploaded image. Please try again." },
      { status: 502 },
    );
  }

  const publicUrl = resolveStoredAssetUrl(assetId, stored);

  try {
    await db.insert(mediaAssets).values({
      id: assetId,
      url: publicUrl,
      pathname: stored.pathname,
      provider: stored.provider,
      mimeType: detected.mime,
      sizeBytes: buffer.byteLength,
    });
  } catch {
    await deleteImageAsset(stored).catch(() => {});
    return NextResponse.json(
      { error: "Failed to save image metadata. Please try again." },
      { status: 500 },
    );
  }

  return NextResponse.json(
    {
      id: assetId,
      url: publicUrl,
      mimeType: detected.mime,
      sizeBytes: buffer.byteLength,
      provider: stored.provider,
    },
    { status: 201 },
  );
}
