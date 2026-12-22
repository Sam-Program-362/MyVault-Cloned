-- Lossless migration: add manual sort_order to entries with deterministic backfill
ALTER TABLE "entries" ADD COLUMN IF NOT EXISTS "sort_order" integer NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS "entries_space_sort_idx" ON "entries" ("space_id", "sort_order");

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
WHERE e.id = r.id;
