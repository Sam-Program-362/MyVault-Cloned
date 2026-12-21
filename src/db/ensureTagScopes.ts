import { sql } from "drizzle-orm";
import { db } from "./index";

let ensuredPromise: Promise<void> | null = null;

/**
 * Idempotently upgrades the `tags` table with `space_id`, `normalized_key`, and `scope_key`
 * without dropping or modifying existing user tag records.
 */
export function ensureTagScopesSchema(): Promise<void> {
  if (!ensuredPromise) {
    ensuredPromise = (async () => {
      await db.execute(
        sql`ALTER TABLE "tags" ADD COLUMN IF NOT EXISTS "space_id" uuid REFERENCES "spaces"("id") ON DELETE CASCADE`,
      );
      await db.execute(sql`ALTER TABLE "tags" ADD COLUMN IF NOT EXISTS "normalized_key" text`);
      await db.execute(
        sql`ALTER TABLE "tags" ADD COLUMN IF NOT EXISTS "scope_key" text DEFAULT '' NOT NULL`,
      );
      await db.execute(
        sql`UPDATE "tags" SET "normalized_key" = translate(btrim("name"), 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz') WHERE "normalized_key" IS NULL OR "normalized_key" = ''`,
      );
      await db.execute(
        sql`UPDATE "tags" SET "scope_key" = COALESCE("space_id"::text, '') WHERE "scope_key" IS DISTINCT FROM COALESCE("space_id"::text, '')`,
      );
      await db.execute(sql`ALTER TABLE "tags" ALTER COLUMN "normalized_key" SET NOT NULL`);
      await db.execute(sql`ALTER TABLE "tags" DROP CONSTRAINT IF EXISTS "tags_name_unique"`);
      await db.execute(
        sql`CREATE UNIQUE INDEX IF NOT EXISTS "tags_scope_normalized_key_idx" ON "tags" ("scope_key", "normalized_key")`,
      );
    })().catch((err) => {
      ensuredPromise = null;
      throw err;
    });
  }
  return ensuredPromise;
}
