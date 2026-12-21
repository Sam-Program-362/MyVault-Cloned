import crypto from "node:crypto";
import { NextResponse } from "next/server";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { mediaAssets } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { detectImageType, MAX_IMAGE_BYTES } from "@/lib/imageValidation";
import { uploadImageAsset } from "@/lib/storage";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  const formData = await request.formData();
  const file = formData.get("file");

  if (!(file instanceof File)) {
    return NextResponse.json({ error: "No file provided" }, { status: 400 });
  }

  if (file.size === 0) {
    return NextResponse.json({ error: "File is empty" }, { status: 400 });
  }

  if (file.size > MAX_IMAGE_BYTES) {
    return NextResponse.json({ error: "File too large (max 8MB)" }, { status: 400 });
  }

  const buffer = Buffer.from(await file.arrayBuffer());
  const detected = detectImageType(buffer);
  if (!detected) {
    return NextResponse.json(
      { error: "Unsupported image format. Only PNG, JPEG, WebP, and GIF images are allowed." },
      { status: 400 },
    );
  }

  const stored = await uploadImageAsset(buffer, detected);

  await ensureMediaAssetsTable();
  await db.insert(mediaAssets).values({
    id: crypto.randomUUID(),
    url: stored.url,
    pathname: stored.pathname,
    provider: stored.provider,
    mimeType: detected.mime,
    sizeBytes: buffer.byteLength,
  });

  return NextResponse.json(
    {
      url: stored.url,
      mimeType: detected.mime,
      sizeBytes: buffer.byteLength,
      provider: stored.provider,
    },
    { status: 201 },
  );
}
