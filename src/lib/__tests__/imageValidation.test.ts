import { describe, expect, it } from "vitest";
import { detectImageType, extractMarkdownImageUrls, formatBytes } from "../imageValidation";

describe("detectImageType (magic bytes)", () => {
  it("detects valid PNG, JPEG, GIF, and WebP headers", () => {
    const png = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d]);
    const jpg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]);
    const gif = new Uint8Array([0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00]);
    const webp = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50]);

    expect(detectImageType(png)).toEqual({ mime: "image/png", ext: "png" });
    expect(detectImageType(jpg)).toEqual({ mime: "image/jpeg", ext: "jpg" });
    expect(detectImageType(gif)).toEqual({ mime: "image/gif", ext: "gif" });
    expect(detectImageType(webp)).toEqual({ mime: "image/webp", ext: "webp" });
  });

  it("rejects SVG, HTML, plain text, and truncated buffers", () => {
    const enc = new TextEncoder();
    expect(detectImageType(enc.encode("<svg xmlns='http://www.w3.org/2000/svg'></svg>"))).toBeNull();
    expect(detectImageType(enc.encode("<html><script>alert(1)</script></html>"))).toBeNull();
    expect(detectImageType(new Uint8Array([0x89, 0x50, 0x4e]))).toBeNull();
  });
});

describe("extractMarkdownImageUrls", () => {
  it("extracts relative, remote, and titled markdown image URLs", () => {
    const md = [
      "Intro ![diagram](/uploads/abc.png)",
      "Second ![](https://blob.vercel-storage.com/myvault/img.webp \"caption\")",
      "Angle ![shot](<https://example.com/photo.jpg>)",
    ].join("\n");
    expect(extractMarkdownImageUrls(md)).toEqual([
      "/uploads/abc.png",
      "https://blob.vercel-storage.com/myvault/img.webp",
      "https://example.com/photo.jpg",
    ]);
  });
});

describe("formatBytes", () => {
  it("formats bytes cleanly", () => {
    expect(formatBytes(0)).toBe("0 B");
    expect(formatBytes(512)).toBe("512 B");
    expect(formatBytes(1536)).toBe("1.5 KB");
    expect(formatBytes(2 * 1024 * 1024)).toBe("2.0 MB");
  });
});
