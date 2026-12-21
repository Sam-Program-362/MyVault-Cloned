import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";

const OUT_DIR = path.join(process.cwd(), "test-results", "visual-screenshots");
const NOW = "2026-10-28T12:00:00.000Z";

const SAMPLE_SPACES = [
  { id: "s-work", name: "Work", description: "Engineering & releases", icon: "💼", color: "#4F46E5", sortOrder: 0, createdAt: NOW, entryCount: 2 },
  { id: "s-recipes", name: "Recipes", description: "Favorite meals", icon: "🍳", color: "#10B981", sortOrder: 1, createdAt: NOW, entryCount: 1 },
  { id: "s-ideas", name: "Ideas", description: "Quick captures", icon: "💡", color: "#F59E0B", sortOrder: 2, createdAt: NOW, entryCount: 0 },
];

const SAMPLE_TAGS = [
  { id: "t-android", name: "Android", color: "#4F46E5", textColor: "#FFFFFF", reusable: true, spaceId: null, normalizedKey: "android", scopeKey: "global", createdAt: NOW },
  { id: "t-ui", name: "UI/UX", color: "#047857", textColor: "#FFFFFF", reusable: true, spaceId: null, normalizedKey: "ui/ux", scopeKey: "global", createdAt: NOW },
  { id: "t-sprint", name: "Sprint-Q4", color: "#B45309", textColor: "#FFFFFF", reusable: true, spaceId: "s-work", normalizedKey: "sprint-q4", scopeKey: "space:s-work", createdAt: NOW },
];

const SAMPLE_ENTRIES = [
  {
    id: "e-1",
    spaceId: "s-work",
    title: "Release Checklist v1.1",
    content:
      "## Ship Criteria\nVerify migration, tag scopes, and offline media cleanup before tagging.\n\n- [x] Syntax-highlighted code cards\n- [x] Sanitized Markdown links\n- [ ] Cloud storage tab\n\n```ts\nexport const version = \"1.1.0\";\nexport function greet(name: string) {\n  return `Hello, ${name}`;\n}\n```\n\n| Check | Status |\n| --- | --- |\n| Unit tests | Passing |\n| Visual audit | Active |\n\n> Keep schemas idempotent and lossless across upgrades.",
    coverImage: null,
    pinned: true,
    createdAt: NOW,
    updatedAt: NOW,
    tags: [SAMPLE_TAGS[0], SAMPLE_TAGS[2]],
  },
  {
    id: "e-2",
    spaceId: "s-work",
    title: "Markdown Renderer Notes",
    content: "Rendered blocks for headings, syntax-highlighted code cards, and framed image previews.\n\n- [x] Code copy button\n- [x] Table scroll",
    coverImage: null,
    pinned: false,
    createdAt: NOW,
    updatedAt: NOW,
    tags: [SAMPLE_TAGS[1]],
  },
];

async function setupMockApi(page: Page, mode: "dark" | "light") {
  const settings = {
    id: "singleton",
    appName: "MyVault",
    accent: "#4F46E5",
    mode,
    fontSize: "md",
    radius: "lg",
    wallpaperUrl: null,
    wallpaperEnabled: false,
    wallpaperOpacity: 35,
    wallpaperBlur: 0,
    updatedAt: NOW,
  };

  await page.route("**/api/**", async (route) => {
    const req = route.request();
    const { pathname } = new URL(req.url());
    const ok = (body: unknown, status = 200) => route.fulfill({ status, json: body });
    if (pathname === "/api/auth/status") return ok({ lockEnabled: false, authenticated: true });
    if (pathname === "/api/storage") {
      return ok({
        provider: "vercel-blob",
        totalBytes: 3_420_160,
        inUseBytes: 2_610_400,
        unusedBytes: 809_760,
        totalCount: 6,
        inUseCount: 4,
        unusedCount: 2,
      });
    }
    if (pathname === "/api/settings") return ok(settings);
    if (pathname === "/api/spaces") return ok(SAMPLE_SPACES);
    if (pathname === "/api/tags") return ok(SAMPLE_TAGS);
    if (pathname === "/api/entries") return ok(SAMPLE_ENTRIES);
    if (pathname.startsWith("/api/entries/")) {
      const id = pathname.split("/").at(-1);
      const found = SAMPLE_ENTRIES.find((e) => e.id === id);
      return found ? ok(found) : ok({ error: "Not found" }, 404);
    }
    return ok({ error: "Unmocked" }, 404);
  });
}

test.beforeAll(() => {
  fs.mkdirSync(OUT_DIR, { recursive: true });
});

for (const vp of [
  { name: "desktop", width: 1440, height: 900 },
  { name: "mobile", width: 390, height: 844 },
]) {
  test(`visual baseline: ${vp.name} dark & light`, async ({ page }) => {
    await page.setViewportSize({ width: vp.width, height: vp.height });

    // 1. Dark mode: Spaces Home -> Entries (Cards & List) -> Editor + Markdown -> Settings (Storage & Tags)
    await setupMockApi(page, "dark");
    await page.goto("/");
    await expect(page.getByText("MyVault").first()).toBeVisible();
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_spaces_home_dark.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: /Work/ }).first().click();
    await expect(page.getByText("Release Checklist v1.1")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_entries_cards_dark.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: "List", exact: true }).click();
    await expect(page.getByText("Release Checklist v1.1")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_entries_list_dark.png`),
      animations: "disabled",
    });

    await page.getByText("Release Checklist v1.1").click();
    await expect(page.getByLabel("Entry content")).toBeVisible();
    await page.getByRole("button", { name: "Preview", exact: true }).click();
    await expect(page.locator("#entry-preview .md-code-card")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_editor_markdown_dark.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: "Close editor" }).click();
    await page.getByRole("button", { name: "Settings", exact: true }).click();
    await page.getByRole("button", { name: "Storage", exact: true }).click();
    await expect(page.getByText("Clean up unused images").first()).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_settings_storage_dark.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: "Tags", exact: true }).click();
    await expect(page.getByText("Saved reusable tags")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_settings_tags_dark.png`),
      animations: "disabled",
    });

    // 2. Light mode: Entries (Cards & List) -> Editor Markdown -> Settings (Storage & Tags)
    await page.unroute("**/api/**");
    await setupMockApi(page, "light");
    await page.goto("/");
    await page.getByRole("button", { name: /Work/ }).first().click();
    await expect(page.getByText("Release Checklist v1.1")).toBeVisible();
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_entries_cards_light.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: "List", exact: true }).click();
    await expect(page.getByText("Release Checklist v1.1")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_entries_list_light.png`),
      animations: "disabled",
    });

    await page.getByText("Release Checklist v1.1").click();
    await page.getByRole("button", { name: "Preview", exact: true }).click();
    await expect(page.locator("#entry-preview .md-code-card")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_editor_markdown_light.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: "Close editor" }).click();
    await page.getByRole("button", { name: "Settings", exact: true }).click();
    await page.getByRole("button", { name: "Storage", exact: true }).click();
    await expect(page.getByText("Clean up unused images").first()).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_settings_storage_light.png`),
      animations: "disabled",
    });

    await page.getByRole("button", { name: "Tags", exact: true }).click();
    await expect(page.getByText("Saved reusable tags")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_settings_tags_light.png`),
      animations: "disabled",
    });
  });
}
