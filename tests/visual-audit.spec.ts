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
  { id: "t-android", name: "Android", color: "#4F46E5", textColor: "#FFFFFF", reusable: true, createdAt: NOW },
  { id: "t-ui", name: "UI/UX", color: "#047857", textColor: "#FFFFFF", reusable: true, createdAt: NOW },
  { id: "t-sprint", name: "Sprint-Q4", color: "#B45309", textColor: "#FFFFFF", reusable: true, createdAt: NOW },
];

const SAMPLE_ENTRIES = [
  {
    id: "e-1",
    spaceId: "s-work",
    title: "Release Checklist v1.1",
    content: "## Ship Criteria\nVerify Room v2 migration, tag scopes, and offline media cleanup before tagging.\n\n```ts\nexport const version = '1.1.0';\n```",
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
    content: "Native Compose blocks for headings, syntax-highlighted code cards, and framed image previews.\n\n- [x] Code copy button\n- [ ] Table scroll",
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

    // 1. Dark mode: Spaces Home -> Entries -> Editor Preview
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

    await page.getByText("Release Checklist v1.1").click();
    await expect(page.getByLabel("Entry content")).toBeVisible();
    await page.screenshot({
      path: path.join(OUT_DIR, `web_${vp.name}_editor_dark.png`),
      animations: "disabled",
    });

    // 2. Light mode: Entries Cards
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
  });
}
