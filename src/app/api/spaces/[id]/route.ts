import { NextResponse } from "next/server";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { spaces } from "@/db/schema";
import { guardApiRequest } from "@/lib/auth";
import { sanitizeHexColor, sanitizeSpaceIcon } from "@/lib/security";

interface Params {
  params: Promise<{ id: string }>;
}

export async function PATCH(request: Request, { params }: Params) {
  const authError = guardApiRequest(request);
  if (authError) return authError;
  const { id } = await params;
  const body = await request.json();

  const allowed: Record<string, unknown> = {};
  for (const field of ["name", "description", "icon", "color", "sortOrder"] as const) {
    if (field in body) allowed[field] = body[field];
  }
  if ("color" in allowed) {
    allowed.color = sanitizeHexColor(typeof allowed.color === "string" ? allowed.color : null, "#6366f1");
  }
  if ("icon" in allowed) {
    allowed.icon = sanitizeSpaceIcon(typeof allowed.icon === "string" ? allowed.icon : null, "📁");
  }

  const [updated] = await db
    .update(spaces)
    .set(allowed)
    .where(eq(spaces.id, id))
    .returning();

  if (!updated) {
    return NextResponse.json({ error: "Space not found" }, { status: 404 });
  }

  return NextResponse.json(updated);
}

export async function DELETE(_request: Request, { params }: Params) {
  const authError = guardApiRequest(_request);
  if (authError) return authError;
  const { id } = await params;
  await db.delete(spaces).where(eq(spaces.id, id));
  return NextResponse.json({ ok: true });
}
