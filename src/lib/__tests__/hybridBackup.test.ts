import { describe, expect, it } from "vitest";
import {
  MANIFEST_ENTRY,
  createZipArchive,
  isSafeArchiveImagePath,
  isZipHeader,
  readZipArchive,
  rewriteMarkdownImageReferences,
  sanitizeArchiveFileName,
} from "@/lib/hybridBackup";

describe("hybridBackup ZIP codec", () => {
  it("round-trips manifest.json (DEFLATE) and images (STORE) with CRC verification", () => {
    const manifest = JSON.stringify({
      version: 2,
      entries: [{ title: "Hello", content: "![pic](images/photo.png)" }],
    });
    const fakePng = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3, 4]);

    const zip = createZipArchive([
      { name: MANIFEST_ENTRY, data: Buffer.from(manifest, "utf8"), compress: true },
      { name: "images/photo.png", data: fakePng, compress: false },
    ]);

    expect(isZipHeader(zip)).toBe(true);
    expect(isZipHeader(Buffer.from('{"version":2}', "utf8"))).toBe(false);

    const parsed = readZipArchive(zip);
    expect(parsed.manifestJson).toBe(manifest);
    expect(parsed.images.size).toBe(1);
    expect(parsed.images.get("images/photo.png")).toEqual(fakePng);
  });

  it("blocks Zip-Slip and unsafe image paths", () => {
    expect(isSafeArchiveImagePath("images/ok-1_2.png")).toBe(true);
    expect(isSafeArchiveImagePath("images/../evil.png")).toBe(false);
    expect(isSafeArchiveImagePath("images/sub/nested.png")).toBe(false);
    expect(isSafeArchiveImagePath("../manifest.json")).toBe(false);

    const maliciousZip = createZipArchive([
      { name: MANIFEST_ENTRY, data: Buffer.from("{}", "utf8") },
      { name: "../evil.png", data: Buffer.from("bad", "utf8") },
    ]);
    expect(() => readZipArchive(maliciousZip)).toThrow(/Unsafe path/i);
  });

  it("enforces Zip-Bomb uncompressed size limits", () => {
    const bigData = Buffer.alloc(1024 * 64, 0x41); // compresses tiny, expands to 64 KB
    const zip = createZipArchive([
      { name: MANIFEST_ENTRY, data: bigData, compress: true },
    ]);

    expect(() =>
      readZipArchive(zip, { maxManifestBytes: 1024 }),
    ).toThrow(/size limit/i);
  });

  it("rejects corrupted CRC-32 entries", () => {
    const zip = createZipArchive([
      { name: MANIFEST_ENTRY, data: Buffer.from('{"version":2}', "utf8"), compress: false },
    ]);
    // Corrupt the last byte of the uncompressed manifest payload inside the local section
    const idx = zip.indexOf('{"version":2}');
    zip[idx + 2] ^= 0xff;
    expect(() => readZipArchive(zip)).toThrow(/Checksum mismatch/i);
  });

  it("rewrites markdown image references while preserving alt text and titles", () => {
    const md = [
      '![Hero Photo](/uploads/abc.png "My Title")',
      "![Unchanged](https://example.com/other.jpg)",
      "![Inline](<images/pic_1.webp>)",
    ].join("\n");

    const map = new Map([
      ["/uploads/abc.png", "images/abc.png"],
      ["images/pic_1.webp", "/uploads/restored-1.webp"],
    ]);

    const rewritten = rewriteMarkdownImageReferences(md, map);
    expect(rewritten).toBe(
      [
        '![Hero Photo](images/abc.png "My Title")',
        "![Unchanged](https://example.com/other.jpg)",
        "![Inline](</uploads/restored-1.webp>)",
      ].join("\n"),
    );
  });

  it("sanitizes archive filenames safely", () => {
    expect(sanitizeArchiveFileName("/uploads/my photo (1).png")).toBe("my_photo__1_.png");
    expect(sanitizeArchiveFileName("../../../..")).toBe("image.bin");
  });
});
