ALTER TABLE "tags" ADD COLUMN IF NOT EXISTS "space_id" uuid REFERENCES "spaces"("id") ON DELETE CASCADE;
ALTER TABLE "tags" ADD COLUMN IF NOT EXISTS "normalized_key" text;
ALTER TABLE "tags" ADD COLUMN IF NOT EXISTS "scope_key" text DEFAULT '' NOT NULL;

UPDATE "tags"
SET "normalized_key" = translate(btrim("name"), 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz')
WHERE "normalized_key" IS NULL OR "normalized_key" = '';

UPDATE "tags"
SET "scope_key" = COALESCE("space_id"::text, '')
WHERE "scope_key" IS DISTINCT FROM COALESCE("space_id"::text, '');

ALTER TABLE "tags" ALTER COLUMN "normalized_key" SET NOT NULL;
ALTER TABLE "tags" DROP CONSTRAINT IF EXISTS "tags_name_unique";
CREATE UNIQUE INDEX IF NOT EXISTS "tags_scope_normalized_key_idx" ON "tags" ("scope_key", "normalized_key");
