CREATE TABLE IF NOT EXISTS "media_assets" (
  "id" uuid PRIMARY KEY NOT NULL,
  "url" text NOT NULL UNIQUE,
  "pathname" text NOT NULL,
  "provider" text DEFAULT 'local' NOT NULL,
  "mime_type" text NOT NULL,
  "size_bytes" integer NOT NULL,
  "created_at" timestamp DEFAULT now() NOT NULL
);
