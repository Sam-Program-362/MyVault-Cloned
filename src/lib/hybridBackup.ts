import { deflateRawSync, inflateRawSync } from "node:zlib";

export const MANIFEST_ENTRY = "manifest.json";
export const IMAGES_PREFIX = "images/";
export const MAX_MANIFEST_BYTES = 64 * 1024 * 1024;
export const MAX_IMAGE_BYTES = 12 * 1024 * 1024;
export const MAX_TOTAL_UNCOMPRESSED_BYTES = 256 * 1024 * 1024;
export const MAX_ZIP_ENTRIES = 2000;

const SAFE_BASENAME_RE = /^[A-Za-z0-9._-]{1,180}$/;
const MARKDOWN_IMAGE_REPLACE_RE =
  /(!\[[^\]]*]\(\s*<?)([^)\s>]+)(>?(?:\s+["'][^"']*["'])?\s*\))/g;

// Precomputed standard IEEE 802.3 CRC-32 table
const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) !== 0 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[i] = c >>> 0;
  }
  return table;
})();

export function crc32(data: Uint8Array): number {
  let crc = 0xffffffff;
  for (let i = 0; i < data.length; i++) {
    crc = CRC_TABLE[(crc ^ data[i]) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

export function isZipHeader(bytes: Uint8Array): boolean {
  if (bytes.length < 4) return false;
  return (
    bytes[0] === 0x50 &&
    bytes[1] === 0x4b &&
    ((bytes[2] === 0x03 && bytes[3] === 0x04) ||
      (bytes[2] === 0x05 && bytes[3] === 0x06))
  );
}

export function isSafeArchiveImagePath(entryName: string): boolean {
  if (!entryName.startsWith(IMAGES_PREFIX)) return false;
  if (entryName.includes("\\") || entryName.includes("\0") || entryName.includes("..")) {
    return false;
  }
  const basename = entryName.slice(IMAGES_PREFIX.length);
  if (!basename || basename.includes("/")) return false;
  return SAFE_BASENAME_RE.test(basename);
}

export function sanitizeArchiveFileName(rawName: string): string {
  const base = rawName
    .split("/")
    .pop()
    ?.split("\\")
    .pop()
    ?.replace(/[^A-Za-z0-9._-]/g, "_")
    .replace(/^\.+|\.+$/g, "") ?? "";
  return base.slice(0, 120) || "image.bin";
}

export function rewriteMarkdownImageReferences(
  content: string,
  replacements: Map<string, string>,
): string {
  if (!content || replacements.size === 0) return content;
  return content.replace(
    MARKDOWN_IMAGE_REPLACE_RE,
    (full, prefix: string, rawTarget: string, suffix: string) => {
      const mapped = replacements.get(rawTarget.trim());
      return mapped ? `${prefix}${mapped}${suffix}` : full;
    },
  );
}

export interface ZipWriteEntry {
  name: string;
  data: Uint8Array;
  compress?: boolean;
}

/**
 * Writes a standard PKZIP archive (method 0 STORE or method 8 DEFLATE)
 * compatible with Android's ZipInputStream, macOS, Windows, and Linux tools.
 */
export function createZipArchive(entries: ZipWriteEntry[]): Buffer {
  const localParts: Buffer[] = [];
  const centralParts: Buffer[] = [];
  let offset = 0;

  for (const entry of entries) {
    const nameBytes = Buffer.from(entry.name, "utf8");
    const raw = Buffer.from(entry.data);
    const checksum = crc32(raw);
    const shouldCompress = entry.compress !== false && raw.length > 0;
    const payload = shouldCompress ? deflateRawSync(raw, { level: 6 }) : raw;
    const method = shouldCompress ? 8 : 0;

    // Local file header (30 bytes + name)
    const localHeader = Buffer.alloc(30);
    localHeader.writeUInt32LE(0x04034b50, 0); // signature
    localHeader.writeUInt16LE(20, 4); // version needed (2.0)
    localHeader.writeUInt16LE(0x0800, 6); // UTF-8 filename flag
    localHeader.writeUInt16LE(method, 8);
    localHeader.writeUInt16LE(0, 10); // mod time
    localHeader.writeUInt16LE(0, 12); // mod date
    localHeader.writeUInt32LE(checksum, 14);
    localHeader.writeUInt32LE(payload.length, 18);
    localHeader.writeUInt32LE(raw.length, 22);
    localHeader.writeUInt16LE(nameBytes.length, 26);
    localHeader.writeUInt16LE(0, 28); // extra len

    localParts.push(localHeader, nameBytes, payload);

    // Central directory header (46 bytes + name)
    const centralHeader = Buffer.alloc(46);
    centralHeader.writeUInt32LE(0x02014b50, 0); // signature
    centralHeader.writeUInt16LE(20, 4); // version made by
    centralHeader.writeUInt16LE(20, 6); // version needed
    centralHeader.writeUInt16LE(0x0800, 8); // UTF-8 flag
    centralHeader.writeUInt16LE(method, 10);
    centralHeader.writeUInt16LE(0, 12);
    centralHeader.writeUInt16LE(0, 14);
    centralHeader.writeUInt32LE(checksum, 16);
    centralHeader.writeUInt32LE(payload.length, 20);
    centralHeader.writeUInt32LE(raw.length, 24);
    centralHeader.writeUInt16LE(nameBytes.length, 28);
    centralHeader.writeUInt16LE(0, 30); // extra len
    centralHeader.writeUInt16LE(0, 32); // comment len
    centralHeader.writeUInt16LE(0, 34); // disk start
    centralHeader.writeUInt16LE(0, 36); // internal attrs
    centralHeader.writeUInt32LE(0, 38); // external attrs
    centralHeader.writeUInt32LE(offset, 42); // relative offset of local header

    centralParts.push(centralHeader, nameBytes);
    offset += localHeader.length + nameBytes.length + payload.length;
  }

  const centralDir = Buffer.concat(centralParts);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0); // EOCD signature
  eocd.writeUInt16LE(0, 4); // disk number
  eocd.writeUInt16LE(0, 6); // disk with CD
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralDir.length, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20); // comment len

  return Buffer.concat([...localParts, centralDir, eocd]);
}

export interface ZipBackupData {
  manifestJson: string;
  images: Map<string, Buffer>;
}

export interface ZipReadLimits {
  maxManifestBytes?: number;
  maxImageBytes?: number;
  maxTotalBytes?: number;
  maxEntries?: number;
}

/**
 * Reads a PKZIP backup archive via its Central Directory (supporting streaming data descriptors
 * written by Java/Android ZipOutputStream) with strict Zip-Slip, CRC-32, and Zip-Bomb guards.
 */
export function readZipArchive(buffer: Buffer, limits: ZipReadLimits = {}): ZipBackupData {
  const maxManifestBytes = limits.maxManifestBytes ?? MAX_MANIFEST_BYTES;
  const maxImageBytes = limits.maxImageBytes ?? MAX_IMAGE_BYTES;
  const maxTotalBytes = limits.maxTotalBytes ?? MAX_TOTAL_UNCOMPRESSED_BYTES;
  const maxEntries = limits.maxEntries ?? MAX_ZIP_ENTRIES;

  if (buffer.length < 22 || !isZipHeader(buffer)) {
    throw new Error("Invalid ZIP backup archive.");
  }

  // Locate End of Central Directory (EOCD) scanning backward up to max comment length (65535)
  const minOffset = Math.max(0, buffer.length - 22 - 65535);
  let eocdOffset = -1;
  for (let pos = buffer.length - 22; pos >= minOffset; pos--) {
    if (buffer.readUInt32LE(pos) === 0x06054b50) {
      eocdOffset = pos;
      break;
    }
  }
  if (eocdOffset < 0) {
    throw new Error("Corrupt ZIP archive (missing End of Central Directory).");
  }

  const totalEntries = buffer.readUInt16LE(eocdOffset + 10);
  const cdSize = buffer.readUInt32LE(eocdOffset + 12);
  const cdOffset = buffer.readUInt32LE(eocdOffset + 16);

  if (totalEntries > maxEntries) {
    throw new Error("Backup archive contains too many files.");
  }
  if (cdOffset + cdSize > eocdOffset) {
    throw new Error("Corrupt ZIP archive (Central Directory out of bounds).");
  }

  let manifestJson: string | null = null;
  const images = new Map<string, Buffer>();
  let totalRead = 0;
  let pos = cdOffset;

  for (let i = 0; i < totalEntries; i++) {
    if (pos + 46 > cdOffset + cdSize) {
      throw new Error("Truncated Central Directory entry.");
    }
    if (buffer.readUInt32LE(pos) !== 0x02014b50) {
      throw new Error("Invalid Central Directory entry signature.");
    }

    const method = buffer.readUInt16LE(pos + 10);
    const expectedCrc = buffer.readUInt32LE(pos + 16);
    const compressedSize = buffer.readUInt32LE(pos + 20);
    const uncompressedSize = buffer.readUInt32LE(pos + 24);
    const nameLen = buffer.readUInt16LE(pos + 28);
    const extraLen = buffer.readUInt16LE(pos + 30);
    const commentLen = buffer.readUInt16LE(pos + 32);
    const localHeaderOffset = buffer.readUInt32LE(pos + 42);

    const name = buffer.subarray(pos + 46, pos + 46 + nameLen).toString("utf8");
    pos += 46 + nameLen + extraLen + commentLen;

    // Skip directory markers (e.g. "images/")
    if (name.endsWith("/")) continue;

    // Strict Zip-Slip validation
    if (name.includes("..") || name.includes("\\") || name.includes("\0") || name.startsWith("/")) {
      throw new Error(`Unsafe path in backup archive: ${name}`);
    }

    const isManifest = name === MANIFEST_ENTRY || name === "backup.json";
    const isImage = isSafeArchiveImagePath(name);
    if (!isManifest && !isImage) {
      if (name.startsWith(IMAGES_PREFIX)) {
        throw new Error(`Unsafe image path in backup archive: ${name}`);
      }
      // Ignore harmless OS metadata files like __MACOSX or .DS_Store
      continue;
    }

    const entryLimit = isManifest ? maxManifestBytes : maxImageBytes;
    if (uncompressedSize > entryLimit) {
      throw new Error(`Entry exceeds size limit: ${name}`);
    }
    if (totalRead + uncompressedSize > maxTotalBytes) {
      throw new Error("Backup archive exceeds maximum uncompressed size.");
    }

    // Read local header to find exact compressed data start
    if (localHeaderOffset + 30 > buffer.length || buffer.readUInt32LE(localHeaderOffset) !== 0x04034b50) {
      throw new Error(`Corrupt local file header for: ${name}`);
    }
    const localNameLen = buffer.readUInt16LE(localHeaderOffset + 26);
    const localExtraLen = buffer.readUInt16LE(localHeaderOffset + 28);
    const dataStart = localHeaderOffset + 30 + localNameLen + localExtraLen;
    const dataEnd = dataStart + compressedSize;
    if (dataEnd > buffer.length) {
      throw new Error(`Truncated file data for: ${name}`);
    }

    const compressedSlice = buffer.subarray(dataStart, dataEnd);
    let data: Buffer;
    if (method === 0) {
      if (compressedSlice.length > entryLimit) {
        throw new Error(`Entry exceeds size limit: ${name}`);
      }
      data = Buffer.from(compressedSlice);
    } else if (method === 8) {
      try {
        data = inflateRawSync(compressedSlice, {
          maxOutputLength: Math.min(entryLimit, maxTotalBytes - totalRead),
        });
      } catch {
        throw new Error(`Failed to decompress entry or size limit exceeded: ${name}`);
      }
    } else {
      throw new Error(`Unsupported ZIP compression method (${method}) for: ${name}`);
    }

    if (crc32(data) !== expectedCrc) {
      throw new Error(`Checksum mismatch for: ${name}`);
    }

    totalRead += data.length;
    if (totalRead > maxTotalBytes) {
      throw new Error("Backup archive exceeds maximum uncompressed size.");
    }

    if (isManifest) {
      // Prefer canonical manifest.json over fallback backup.json
      if (manifestJson === null || name === MANIFEST_ENTRY) {
        manifestJson = data.toString("utf8");
      }
    } else if (isImage) {
      images.set(name, data);
    }
  }

  if (manifestJson === null) {
    throw new Error("Backup ZIP is missing manifest.json.");
  }

  return { manifestJson, images };
}
