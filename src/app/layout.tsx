import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { eq } from "drizzle-orm";
import { db } from "@/db";
import { settings } from "@/db/schema";
import { AppDataProvider } from "@/context/AppDataContext";
import PwaManager from "@/components/PwaManager";
import "./globals.css";

// On Android, let the writing surface resize instead of sitting beneath the keyboard.
// viewportFit: "cover" enables edge-to-edge full-screen standalone display on iOS notch devices.
export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",
  interactiveWidget: "resizes-content",
  themeColor: [
    { media: "(prefers-color-scheme: dark)", color: "#191918" },
    { media: "(prefers-color-scheme: light)", color: "#F9F8F6" },
  ],
};

async function getSettingsSafe() {
  try {
    const rows = await db.select().from(settings).where(eq(settings.id, "singleton")).limit(1);
    return rows[0] ?? null;
  } catch {
    return null;
  }
}

export async function generateMetadata(): Promise<Metadata> {
  const row = await getSettingsSafe();
  const name = row?.appName || "MyVault";
  return {
    title: name,
    applicationName: name,
    description: "Organize prompts, notes and media into searchable spaces.",
    manifest: "/manifest.webmanifest",
    appleWebApp: {
      capable: true,
      title: name,
      statusBarStyle: "black-translucent",
    },
    icons: {
      icon: [
        { url: "/icons/icon-192.png", sizes: "192x192", type: "image/png" },
        { url: "/icons/icon-512.png", sizes: "512x512", type: "image/png" },
      ],
      apple: [{ url: "/icons/apple-touch-icon.png", sizes: "180x180", type: "image/png" }],
    },
    other: {
      "mobile-web-app-capable": "yes",
    },
  };
}

const FONT_SCALES: Record<string, number> = { sm: 0.9, md: 1, lg: 1.12, xl: 1.26 };
const RADIUS_SCALES: Record<string, string> = {
  none: "0px",
  sm: "0.4rem",
  md: "0.75rem",
  lg: "1.1rem",
  xl: "1.6rem",
};

export default async function RootLayout({ children }: { children: ReactNode }) {
  const row = await getSettingsSafe();
  const accent = row?.accent || "#6366f1";
  const fontScale = FONT_SCALES[row?.fontSize || "md"] ?? 1;
  const radius = RADIUS_SCALES[row?.radius || "lg"] ?? "1.1rem";
  const isDark = row?.mode === "dark";

  return (
    <html
      lang="en"
      className={isDark ? "dark" : undefined}
      style={{
        ["--accent" as string]: accent,
        ["--font-scale" as string]: fontScale,
        ["--radius-ui" as string]: radius,
      }}
    >
      <body className="antialiased">
        <AppDataProvider>
          {children}
          <PwaManager />
        </AppDataProvider>
      </body>
    </html>
  );
}
