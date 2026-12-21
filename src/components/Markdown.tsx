"use client";

import { useEffect, useState, type ComponentPropsWithoutRef, type ReactNode } from "react";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import rehypeHighlight from "rehype-highlight";
import rehypeSanitize, { defaultSchema } from "rehype-sanitize";
import { Check, Copy, X } from "lucide-react";
import { sanitizeSafeUrl } from "@/lib/security";

const SANITIZE_SCHEMA = {
  ...defaultSchema,
  attributes: {
    ...defaultSchema.attributes,
    code: [...(defaultSchema.attributes?.code ?? []), ["className", /^language-[a-z0-9_+-]+$/i, "hljs"]],
    span: [...(defaultSchema.attributes?.span ?? []), ["className", /^hljs-[a-z0-9_-]+$/i]],
    input: [
      ...(defaultSchema.attributes?.input ?? []),
      ["type", "checkbox"],
      ["checked", true],
      ["disabled", true],
    ],
  },
};

function extractText(node: ReactNode): string {
  if (typeof node === "string" || typeof node === "number") return String(node);
  if (Array.isArray(node)) return node.map(extractText).join("");
  if (node && typeof node === "object" && "props" in node) {
    const props = (node as { props?: { children?: ReactNode } }).props;
    return extractText(props?.children ?? "");
  }
  return "";
}

function extractLanguage(children: ReactNode): string {
  if (children && typeof children === "object" && "props" in children) {
    const className = String((children as { props?: { className?: string } }).props?.className ?? "");
    const match = className.match(/language-([a-z0-9_+-]+)/i);
    if (match?.[1]) return match[1].toUpperCase();
  }
  return "TEXT";
}

function CodeBlock({ children }: { children?: ReactNode }) {
  const [copied, setCopied] = useState(false);
  const language = extractLanguage(children);
  const rawCode = extractText(children).replace(/\n$/, "");

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(rawCode);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard may be blocked in insecure contexts.
    }
  };

  return (
    <div className="md-code-card">
      <div className="md-code-header">
        <span className="md-code-lang">{language}</span>
        <button
          type="button"
          onClick={() => void handleCopy()}
          className="md-code-copy"
          aria-label={copied ? "Copied code" : "Copy code"}
        >
          {copied ? <Check size={13} /> : <Copy size={13} />}
          <span>{copied ? "Copied" : "Copy"}</span>
        </button>
      </div>
      <pre className="md-code-pre">{children}</pre>
    </div>
  );
}

function SafeLink({ href, children, ...rest }: ComponentPropsWithoutRef<"a">) {
  const safeHref = sanitizeSafeUrl(href);
  if (!safeHref) return <span>{children}</span>;
  const isExternal = /^https?:/i.test(safeHref);
  return (
    <a
      {...rest}
      href={safeHref}
      target={isExternal ? "_blank" : undefined}
      rel={isExternal ? "noopener noreferrer" : undefined}
    >
      {children}
    </a>
  );
}

function ScrollableTable({ children }: ComponentPropsWithoutRef<"table">) {
  return (
    <div className="md-table-wrap">
      <table>{children}</table>
    </div>
  );
}

export default function Markdown({ content }: { content: string }) {
  const [lightbox, setLightbox] = useState<{ src: string; alt: string } | null>(null);

  useEffect(() => {
    if (!lightbox) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setLightbox(null);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [lightbox]);

  return (
    <>
      <div className="md-body">
        <ReactMarkdown
          remarkPlugins={[remarkGfm]}
          rehypePlugins={[
            [rehypeHighlight, { detect: false, ignoreMissing: true }],
            [rehypeSanitize, SANITIZE_SCHEMA],
          ]}
          urlTransform={(url) => sanitizeSafeUrl(url, { allowDataImage: true }) ?? ""}
          components={{
            pre: CodeBlock,
            a: SafeLink,
            table: ScrollableTable,
            img: ({ src, alt }) => {
              const safeSrc = typeof src === "string" ? sanitizeSafeUrl(src, { allowDataImage: true }) : null;
              if (!safeSrc) return null;
              return (
                <button
                  type="button"
                  onClick={() => setLightbox({ src: safeSrc, alt: alt ?? "Image preview" })}
                  className="md-image-frame w-full cursor-zoom-in text-left"
                  aria-label={`View image: ${alt || "Embedded image"}`}
                >
                  {/* User-provided images may be relative uploads, Blob URLs, or data URIs. */}
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img src={safeSrc} alt={alt ?? ""} loading="lazy" />
                </button>
              );
            },
          }}
        >
          {content || "*Nothing here yet.*"}
        </ReactMarkdown>
      </div>

      {lightbox && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-label="Image lightbox"
          onClick={() => setLightbox(null)}
        >
          <button
            type="button"
            onClick={() => setLightbox(null)}
            aria-label="Close image preview"
            className="absolute top-4 right-4 flex h-10 w-10 items-center justify-center rounded-full bg-black/60 text-white hover:bg-black/80"
          >
            <X size={20} />
          </button>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            src={lightbox.src}
            alt={lightbox.alt}
            onClick={(e) => e.stopPropagation()}
            className="max-h-[90vh] max-w-[92vw] rounded-xl object-contain shadow-2xl"
          />
        </div>
      )}
    </>
  );
}
