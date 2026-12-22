import { NextResponse } from "next/server";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { spaces } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { isUuid } from "@/lib/security";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  const body = await request.json().catch(() => null);
  const orderedIds: unknown = body?.orderedIds;
  if (
    !Array.isArray(orderedIds) ||
    orderedIds.length === 0 ||
    orderedIds.some((id) => typeof id !== "string" || !id.trim())
  ) {
    return NextResponse.json({ error: "orderedIds must be a non-empty array of IDs" }, { status: 400 });
  }

  const uniqueIds = Array.from(new Set(orderedIds as string[]));
  await db.transaction(async (tx) => {
    for (let index = 0; index < uniqueIds.length; index += 1) {
      await tx
        .update(spaces)
        .set({ sortOrder: index })
        .where(eq(spaces.id, uniqueIds[index]));
    }
  });

  return NextResponse.json({ ok: true });
}
