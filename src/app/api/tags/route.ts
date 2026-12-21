import { NextResponse } from "next/server";
import { and, asc, eq } from "drizzle-orm";
import { db } from "@/db";
import { ensureTagScopesSchema } from "@/db/ensureTagScopes";
import { tags } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { sanitizeHexColor } from "@/lib/security";
import {
  normalizeDisplayName,
  normalizeTagKey,
  tagScopeKey,
  visibleTagsForSpace,
} from "@/lib/tagIdentity";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await ensureTagScopesSchema();
  const rows = await db.select().from(tags).orderBy(asc(tags.name));

  const { searchParams } = new URL(request.url);
  const spaceId = searchParams.get("spaceId");
  if (spaceId) {
    return NextResponse.json(visibleTagsForSpace(rows, spaceId));
  }
  return NextResponse.json(rows);
}

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  await ensureTagScopesSchema();
  const body = await request.json();

  if (!body.name || typeof body.name !== "string") {
    return NextResponse.json({ error: "Tag name is required" }, { status: 400 });
  }

  const name = normalizeDisplayName(body.name);
  const normalizedKey = normalizeTagKey(name);
  if (!name || !normalizedKey) {
    return NextResponse.json({ error: "Tag name is required" }, { status: 400 });
  }

  const spaceId = typeof body.spaceId === "string" && body.spaceId.trim() ? body.spaceId.trim() : null;
  const scopeKey = tagScopeKey(spaceId);

  const [match] = await db
    .select()
    .from(tags)
    .where(and(eq(tags.scopeKey, scopeKey), eq(tags.normalizedKey, normalizedKey)))
    .limit(1);

  if (match) {
    return NextResponse.json(match);
  }

  const [created] = await db
    .insert(tags)
    .values({
      id: crypto.randomUUID(),
      name,
      color: sanitizeHexColor(body.color, "#6366f1"),
      textColor: sanitizeHexColor(body.textColor, "#ffffff"),
      reusable: body.reusable === undefined ? true : Boolean(body.reusable),
      spaceId,
      normalizedKey,
      scopeKey,
    })
    .returning();

  return NextResponse.json(created, { status: 201 });
}
