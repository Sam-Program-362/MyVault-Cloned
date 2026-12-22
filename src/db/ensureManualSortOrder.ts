import { sql } from "drizzle-orm";
import { db } from "./index";

let ensuredPromise: Promise<void> | null = null;

/**
 * Idempotently upgrades the `entries` table with `sort_order` and its composite index,
 * backfilling deterministic ordering per `(space_id, pinned)` without mutating `updated_at`.
 */
export function ensureManualSortOrderSchema(): Promise<void> {
  if (!ensuredPromise) {
    ensuredPromise = (async () => {
      await db.execute(
        sql`ALTER TABLE "entries" ADD COLUMN IF NOT EXISTS "sort_order" integer NOT NULL DEFAULT 0`,
      );
      await db.execute(
        sql`CREATE INDEX IF NOT EXISTS "entries_space_sort_idx" ON "entries" ("space_id", "sort_order")`,
      );
      await db.execute(sql`
        WITH ranked AS (
          SELECT
            id,
            ROW_NUMBER() OVER (
              PARTITION BY space_id, pinned
              ORDER BY updated_at DESC, id ASC
            ) - 1 AS rn
          FROM "entries"
          WHERE space_id IN (
            SELECT space_id
            FROM "entries"
            GROUP BY space_id
            HAVING COUNT(*) > 1 AND MIN(sort_order) = 0 AND MAX(sort_order) = 0
          )
        )
        UPDATE "entries" e
        SET sort_order = r.rn
        FROM ranked r
        WHERE e.id = r.id
      `);
    })().catch((err) => {
      ensuredPromise = null;
      throw err;
    });
  }
  return ensuredPromise;
}
