import { sql } from "drizzle-orm";
import { db } from "./index";

let ensuredPromise: Promise<void> | null = null;

/**
 * Idempotently ensures the `media_assets` table exists without modifying or dropping existing tables.
 */
export function ensureMediaAssetsTable(): Promise<void> {
  if (!ensuredPromise) {
    ensuredPromise = db
      .execute(
        sql`CREATE TABLE IF NOT EXISTS "media_assets" (
          "id" uuid PRIMARY KEY NOT NULL,
          "url" text NOT NULL UNIQUE,
          "pathname" text NOT NULL,
          "provider" text DEFAULT 'local' NOT NULL,
          "mime_type" text NOT NULL,
          "size_bytes" integer NOT NULL,
          "created_at" timestamp DEFAULT now() NOT NULL
        )`,
      )
      .then(() => undefined)
      .catch((err) => {
        ensuredPromise = null;
        throw err;
      });
  }
  return ensuredPromise;
}
