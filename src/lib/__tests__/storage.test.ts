import { afterEach, describe, expect, it } from "vitest";
import {
  buildMediaFileUrl,
  getBlobAccessMode,
  resolveStoredAssetUrl,
} from "../storage";

describe("storage private blob helpers", () => {
  const originalBlobAccess = process.env.BLOB_ACCESS;

  afterEach(() => {
    if (originalBlobAccess === undefined) {
      delete process.env.BLOB_ACCESS;
    } else {
      process.env.BLOB_ACCESS = originalBlobAccess;
    }
  });

  it("defaults Vercel Blob access mode to private", () => {
    delete process.env.BLOB_ACCESS;
    expect(getBlobAccessMode()).toBe("private");
  });

  it("supports explicit public override via BLOB_ACCESS=public", () => {
    process.env.BLOB_ACCESS = "public";
    expect(getBlobAccessMode()).toBe("public");
  });

  it("resolves private vercel-blob assets to same-origin proxy URLs", () => {
    delete process.env.BLOB_ACCESS;
    const id = "11111111-2222-4333-8444-555555555555";
    expect(
      resolveStoredAssetUrl(id, {
        url: "https://example.private.blob.vercel-storage.com/myvault/img.jpg",
        pathname: "myvault/img.jpg",
        provider: "vercel-blob",
      }),
    ).toBe(buildMediaFileUrl(id));
  });

  it("keeps direct URL for local storage assets", () => {
    const id = "11111111-2222-4333-8444-555555555555";
    expect(
      resolveStoredAssetUrl(id, {
        url: "/uploads/img.jpg",
        pathname: "img.jpg",
        provider: "local",
      }),
    ).toBe("/uploads/img.jpg");
  });
});
