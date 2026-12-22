import { NextResponse } from "next/server";
import { asc, count, eq, sql } from "drizzle-orm";
import { db } from "@/db";
import { entries, spaces } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { sanitizeHexColor, sanitizeSpaceIcon } from "@/lib/security";

export async function GET(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;
  const rows = await db
    .select({
      id: spaces.id,
      name: spaces.name,
      description: spaces.description,
      icon: spaces.icon,
      color: spaces.color,
      sortOrder: spaces.sortOrder,
      createdAt: spaces.createdAt,
      entryCount: count(entries.id),
    })
    .from(spaces)
    .leftJoin(entries, eq(entries.spaceId, spaces.id))
    .groupBy(spaces.id)
    .orderBy(asc(spaces.sortOrder), asc(spaces.createdAt));

  return NextResponse.json(rows);
}

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;
  const body = await request.json();

  if (!body.name || typeof body.name !== "string") {
    return NextResponse.json({ error: "Space name is required" }, { status: 400 });
  }

  const [maxRow] = await db
    .select({ maxOrder: sql<number>`COALESCE(MAX(${spaces.sortOrder}), -1)` })
    .from(spaces);
  const nextSortOrder = Number(maxRow?.maxOrder ?? -1) + 1;

  const [created] = await db
    .insert(spaces)
    .values({
      id: crypto.randomUUID(),
      name: body.name.trim(),
      description: body.description?.trim() || null,
      icon: sanitizeSpaceIcon(body.icon, "📁"),
      color: sanitizeHexColor(body.color, "#6366f1"),
      sortOrder: nextSortOrder,
    })
    .returning();

  return NextResponse.json({ ...created, entryCount: 0 }, { status: 201 });
}
