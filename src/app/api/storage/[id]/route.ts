import { NextResponse } from "next/server";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { mediaAssets } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { isUuid } from "@/lib/security";
import { deleteImageAsset } from "@/lib/storage";

export const dynamic = "force-dynamic";

interface Params {
  params: Promise<{ id: string }>;
}

export async function DELETE(request: Request, { params }: Params) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  const { id } = await params;
  if (!isUuid(id)) {
    return NextResponse.json({ error: "Invalid media asset id" }, { status: 400 });
  }

  await ensureMediaAssetsTable();

  const [asset] = await db.select().from(mediaAssets).where(eq(mediaAssets.id, id)).limit(1);
  if (!asset) {
    return NextResponse.json({ error: "Media asset not found" }, { status: 404 });
  }

  await deleteImageAsset(asset);
  await db.delete(mediaAssets).where(eq(mediaAssets.id, id));

  return NextResponse.json({ ok: true, id });
}
