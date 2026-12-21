import { NextResponse } from "next/server";
import { and, eq, ne } from "drizzle-orm";
import { db } from "@/db";
import { ensureTagScopesSchema } from "@/db/ensureTagScopes";
import { tags } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { sanitizeHexColor } from "@/lib/security";
import { normalizeDisplayName, normalizeTagKey, tagScopeKey } from "@/lib/tagIdentity";

export const dynamic = "force-dynamic";

interface Params {
  params: Promise<{ id: string }>;
}

export async function PATCH(request: Request, { params }: Params) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await ensureTagScopesSchema();
  const { id } = await params;
  const body = await request.json();

  const [existing] = await db.select().from(tags).where(eq(tags.id, id)).limit(1);
  if (!existing) {
    return NextResponse.json({ error: "Tag not found" }, { status: 404 });
  }

  const nextName =
    typeof body.name === "string" ? normalizeDisplayName(body.name) : existing.name;
  const nextNormalizedKey = normalizeTagKey(nextName);
  if (!nextName || !nextNormalizedKey) {
    return NextResponse.json({ error: "Tag name is required" }, { status: 400 });
  }

  const nextSpaceId =
    "spaceId" in body
      ? typeof body.spaceId === "string" && body.spaceId.trim()
        ? body.spaceId.trim()
        : null
      : existing.spaceId;
  const nextScopeKey = tagScopeKey(nextSpaceId);

  const [conflict] = await db
    .select({ id: tags.id })
    .from(tags)
    .where(
      and(
        eq(tags.scopeKey, nextScopeKey),
        eq(tags.normalizedKey, nextNormalizedKey),
        ne(tags.id, id),
      ),
    )
    .limit(1);

  if (conflict) {
    return NextResponse.json(
      { error: "A tag with that name already exists in this scope." },
      { status: 409 },
    );
  }

  const allowed: Record<string, unknown> = {
    name: nextName,
    normalizedKey: nextNormalizedKey,
    spaceId: nextSpaceId,
    scopeKey: nextScopeKey,
  };
  if ("color" in body) allowed.color = sanitizeHexColor(body.color, existing.color);
  if ("textColor" in body) allowed.textColor = sanitizeHexColor(body.textColor, existing.textColor);
  if ("reusable" in body) allowed.reusable = Boolean(body.reusable);

  const [updated] = await db
    .update(tags)
    .set(allowed)
    .where(eq(tags.id, id))
    .returning();

  return NextResponse.json(updated);
}

export async function DELETE(_request: Request, { params }: Params) {
  const authError = guardApiRequest(_request);
  if (authError) return authError;

  await ensureTagScopesSchema();
  const { id } = await params;
  await db.delete(tags).where(eq(tags.id, id));
  return NextResponse.json({ ok: true });
}
