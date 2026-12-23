import { NextResponse } from "next/server";
import { and, eq } from "drizzle-orm";
import { db } from "@/db";
import { ensureManualSortOrderSchema } from "@/db/ensureManualSortOrder";
import { entries } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { isUuid } from "@/lib/security";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await ensureManualSortOrderSchema();
  const body = await request.json().catch(() => null);
  const spaceId = typeof body?.spaceId === "string" ? body.spaceId.trim() : "";
  const pinned = typeof body?.pinned === "boolean" ? body.pinned : null;
  const orderedIds: unknown = body?.orderedIds;

  if (
    !spaceId ||
    pinned === null ||
    !Array.isArray(orderedIds) ||
    orderedIds.length === 0 ||
    orderedIds.some((id) => typeof id !== "string" || !id.trim())
  ) {
    return NextResponse.json(
      { error: "spaceId, pinned (boolean), and non-empty orderedIds are required" },
      { status: 400 },
    );
  }

  const uniqueIds = Array.from(new Set(orderedIds as string[]));
  await db.transaction(async (tx) => {
    for (let index = 0; index < uniqueIds.length; index += 1) {
      await tx
        .update(entries)
        .set({ sortOrder: index })
        .where(
          and(
            eq(entries.id, uniqueIds[index]),
            eq(entries.spaceId, spaceId),
            eq(entries.pinned, pinned),
          ),
        );
    }
  });

  return NextResponse.json({ ok: true });
}
