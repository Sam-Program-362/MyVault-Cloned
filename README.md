# MyVault

A personal knowledge vault and Markdown workspace with independent **Web** (Next.js + PostgreSQL) and **Android** (native Kotlin + Jetpack Compose + Room) editions.

## Editions

- **Web (`src/`):** Next.js 16 (App Router), React 19, Tailwind CSS v4, Drizzle ORM + PostgreSQL (Neon), Markdown rendering with GFM, Spaces, Tags, Cover Images, and JSON Backup/Import.
- **Android (`android/`):** Native Kotlin + Jetpack Compose (`com.myvault.app`, minSdk 24, targetSdk 34), offline-first Room database, DataStore preferences, private local media storage, and JSON Backup/Import. Zero `INTERNET` permission.

> Android and Web operate as independent local/hosted editions with feature parity and portable JSON backup/export; there is no automatic cloud sync between them.

## Local Development

### Web

```bash
npm install
cp .env.example .env.local # configure DATABASE_URL
npm run dev
```

Checks:

```bash
npm run typecheck
npm run lint
npm run build
```

### Android

Requires JDK 17 and Android SDK 34:

```bash
cd android
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

See [`android/README.md`](android/README.md) for signing configuration and APK verification steps.

## CI/CD

- **`.github/workflows/ci.yml`** — Fast checks on pull requests and pushes to `main`: Web typecheck/lint/build and Android unit tests + debug APK build.
- **`.github/workflows/release-and-snapshots.yml`** — Manual (`workflow_dispatch`) and tag-triggered (`v*`) builds for signed Android release APKs.

## License

[MIT](LICENSE)
