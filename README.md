# MyVault

A personal knowledge vault and Markdown workspace with independent **Web** (Next.js + PostgreSQL) and **Android** (native Kotlin + Jetpack Compose + Room) editions sharing a unified visual identity.

## Editions

- **Web (`src/`):** Next.js 16 (App Router), React 19, Tailwind CSS v4, Drizzle ORM (`drizzle.config.ts`) + PostgreSQL (Neon), Markdown rendering with GFM, Spaces, Tags, Cover Images, and JSON Backup/Import.
- **Android (`android/`):** Native Kotlin + Jetpack Compose (`com.myvault.app`, v1.1.0, minSdk 24, targetSdk 34), offline-first Room database, DataStore preferences, private local media storage, inline note images, space-scoped tags, and JSON Backup/Import. Zero `INTERNET` permission.

> Android and Web operate as independent local/hosted editions with feature parity and portable JSON backup/export; there is no automatic cloud sync between them.

## Local Development

### Web

```bash
npm install
cp .env.example .env.local # configure DATABASE_URL, DATABASE_URL_UNPOOLED, and optional Blob/Vault vars
npm run dev
```

Checks & Visual Verification:

```bash
npm run typecheck
npm run lint
npm test
npm run build
npm run test:visual
```

### Android

Requires JDK 17 and Android SDK 34:

```bash
cd android
./gradlew --no-daemon :app:testDebugUnitTest :app:recordRoborazziDebug :app:assembleDebug
```

See [`android/README.md`](android/README.md) for signing configuration, Roborazzi visual tests, and APK verification steps.

## CI/CD

- **`.github/workflows/ci.yml`** — Fast checks on pull requests and pushes to `main`: Web typecheck, lint, Vitest unit tests, production build, and Playwright visual snapshots (`myvault-web-ui-screenshots`), plus Android unit tests, Roborazzi JVM UI screenshots (`myvault-ui-screenshots`), and debug APK build (`myvault-debug-apk`).
- **`.github/workflows/release-and-snapshots.yml`** — Manual (`workflow_dispatch`) and tag-triggered (`v*`) builds for signed Android release APKs using repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.
