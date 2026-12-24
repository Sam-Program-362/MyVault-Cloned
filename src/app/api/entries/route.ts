import { NextResponse } from "next/server";
import { and, asc, desc, eq, exists, ilike, inArray, or, sql, type SQL } from "drizzle-orm";
import { db } from "@/db";
import { ensureManualSortOrderSchema } from "@/db/ensureManualSortOrder";
import { ensureTagScopesSchema } from "@/db/ensureTagScopes";
import { entries, entryTags, tags } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";

type TagRow = typeof tags.$inferSelect;

const LIST_PREVIEW_CHARS = 400;

function isMissingSchemaError(err: unknown): boolean {
  const code = (err as { code?: string; cause?: { code?: string } } | null)?.code
    ?? (err as { cause?: { code?: string } } | null)?.cause?.code;
  return code === "42703" || code === "42P01";
}

async function withSchemaFallback<T>(operation: () => Promise<T>): Promise<T> {
  try {
    return await operation();
  } catch (err) {
    if (!isMissingSchemaError(err)) throw err;
    await Promise.all([ensureTagScopesSchema(), ensureManualSortOrderSchema()]);
    return operation();
  }
}

async function attachTags<T extends { id: string }>(rows: T[]) {
  if (rows.length === 0) return rows.map((r) => ({ ...r, tags: [] as TagRow[] }));

  const ids = rows.map((r) => r.id);
  const joined = await db
    .select({
      entryId: entryTags.entryId,
      tag: tags,
    })
    .from(entryTags)
    .innerJoin(tags, eq(tags.id, entryTags.tagId))
    .where(inArray(entryTags.entryId, ids));

  const map = new Map<string, TagRow[]>();
  for (const row of joined) {
    const list = map.get(row.entryId) ?? [];
    list.push(row.tag);
    map.set(row.entryId, list);
  }

  return rows.map((r) => ({ ...r, tags: map.get(r.id) ?? [] }));
}

export async function GET(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  const { searchParams } = new URL(request.url);
  const spaceId = searchParams.get("spaceId");
  const search = searchParams.get("q")?.trim();
  const tagId = searchParams.get("tagId");

  const conditions: Array<SQL | undefined> = [];
  if (spaceId) conditions.push(eq(entries.spaceId, spaceId));
  if (search) {
    conditions.push(
      or(ilike(entries.title, `%${search}%`), ilike(entries.content, `%${search}%`)),
    );
  }
  if (tagId) {
    conditions.push(
      exists(
        db
          .select({ one: sql`1` })
          .from(entryTags)
          .where(and(eq(entryTags.entryId, entries.id), eq(entryTags.tagId, tagId))),
      ),
    );
  }

  const withTags = await withSchemaFallback(async () => {
    const rows = await db
      .select({
        id: entries.id,
        spaceId: entries.spaceId,
        title: entries.title,
        content: sql<string>`LEFT(${entries.content}, ${LIST_PREVIEW_CHARS})`,
        coverImage: entries.coverImage,
        pinned: entries.pinned,
        sortOrder: entries.sortOrder,
        createdAt: entries.createdAt,
        updatedAt: entries.updatedAt,
      })
      .from(entries)
      .where(conditions.length ? and(...conditions) : undefined)
      .orderBy(desc(entries.pinned), asc(entries.sortOrder), desc(entries.updatedAt));

    return attachTags(rows);
  });

  return NextResponse.json(withTags);
}

export async function POST(request: Request) {
  const authError = guardApiRequest(request);
  if (authError) return authError;

  const body = await request.json();

  if (!body.spaceId) {
    return NextResponse.json({ error: "spaceId is required" }, { status: 400 });
  }

  const isPinned = Boolean(body.pinned);
  const withTags = await withSchemaFallback(async () => {
    const [minRow] = await db
      .select({ minOrder: sql<number>`COALESCE(MIN(${entries.sortOrder}), 1)` })
      .from(entries)
      .where(and(eq(entries.spaceId, body.spaceId), eq(entries.pinned, isPinned)));
    const nextSortOrder = Number(minRow?.minOrder ?? 1) - 1;

    const id = crypto.randomUUID();
    const [created] = await db
      .insert(entries)
      .values({
        id,
        spaceId: body.spaceId,
        title: body.title?.trim() || "Untitled entry",
        content: body.content ?? "",
        coverImage: body.coverImage || null,
        pinned: isPinned,
        sortOrder: nextSortOrder,
      })
      .returning();

    const tagIds: string[] = Array.isArray(body.tagIds) ? body.tagIds : [];
    if (tagIds.length > 0) {
      await db.insert(entryTags).values(tagIds.map((tagId) => ({ entryId: id, tagId })));
    }

    const [attached] = await attachTags([created]);
    return attached;
  });

  return NextResponse.json(withTags, { status: 201 });
}

export const dynamic = "force-dynamic";
