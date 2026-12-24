import { NextResponse } from "next/server";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { ensureMediaAssetsTable } from "@/db/ensureMediaAssets";
import { mediaAssets } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { isUuid } from "@/lib/security";
import { getBlobImageStream, readLocalImageAsset } from "@/lib/storage";

export const dynamic = "force-dynamic";

interface Params {
  params: Promise<{ id: string }>;
}

const IMMUTABLE_PRIVATE_CACHE = "private, max-age=31536000, immutable";

export async function GET(request: Request, { params }: Params) {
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

  if (asset.provider === "local") {
    const bytes = await readLocalImageAsset(asset.pathname);
    if (!bytes) {
      return NextResponse.json({ error: "Media file not found" }, { status: 404 });
    }
    return new NextResponse(new Uint8Array(bytes), {
      status: 200,
      headers: {
        "Content-Type": asset.mimeType,
        "Cache-Control": IMMUTABLE_PRIVATE_CACHE,
        "X-Content-Type-Options": "nosniff",
      },
    });
  }

  if (asset.provider === "vercel-blob") {
    try {
      const ifNoneMatch = request.headers.get("if-none-match") ?? undefined;
      const result = await getBlobImageStream(asset.pathname || asset.url, ifNoneMatch);
      if (!result) {
        return NextResponse.json({ error: "Media file not found" }, { status: 404 });
      }
      if (result.statusCode === 304) {
        return new NextResponse(null, {
          status: 304,
          headers: {
            ETag: result.blob.etag,
            "Cache-Control": IMMUTABLE_PRIVATE_CACHE,
          },
        });
      }
      return new NextResponse(result.stream, {
        status: 200,
        headers: {
          "Content-Type": asset.mimeType || result.blob.contentType || "application/octet-stream",
          ETag: result.blob.etag,
          "Cache-Control": IMMUTABLE_PRIVATE_CACHE,
          "X-Content-Type-Options": "nosniff",
        },
      });
    } catch {
      return NextResponse.json({ error: "Unable to load media file" }, { status: 502 });
    }
  }

  return NextResponse.json({ error: "Unsupported media storage provider" }, { status: 404 });
}
