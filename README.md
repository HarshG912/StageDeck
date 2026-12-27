# StageDeck

Serverless 6-digit code presentation launcher & phone remote built with **Supabase**, **React + Vite (Vercel)**, and **Android (Kotlin + Jetpack Compose)**.

- **Zero custom backend servers** — uses Supabase Postgres, private Storage (`decks`), Realtime Broadcast (`room:{code}`), Edge Functions (`end-session`, `get-slide-urls`), and `pg_cron` 2-hour TTL cleanup.
- **Privacy-first guest viewer** — slides are fetched with `Cache-Control: no-store` into in-memory Blob URLs only (no Service Worker caching). In Privacy Mode (default), at most **2 slides** (`N` and `N+1`) exist in guest RAM at any moment, and `N-1` is immediately revoked on advance.
- **On-device Android PDF rendering** — uses native `PdfRenderer` to render crisp `>=1920px` WebP slides without heavy PPTX SDKs.
- **100% local presenter notes** — `.txt`/`.md` notes stay strictly on the Android device in `SharedPreferences` and are never uploaded or broadcast.

---

## Directory Structure

```text
/supabase/
  config.toml
  migrations/001_init.sql
  functions/
    end-session/index.ts
    get-slide-urls/index.ts
/web-viewer/
  .env.example
  vercel.json
  src/
/android-controller/
  local.properties.example
  app/src/main/java/com/stagedeck/controller/
```

---

## 1. Supabase Setup

1. Create a new project in the [Supabase Dashboard](https://supabase.com/dashboard).
2. Apply the SQL schema, private `decks` bucket, RLS policies, and cleanup function:
   - Using Supabase CLI:
     ```bash
     supabase link --project-ref <YOUR_PROJECT_REF>
     supabase db push
     ```
   - Or paste the contents of [001_init.sql](file:///e:/presentation%20deck/supabase/migrations/001_init.sql) into **SQL Editor** and run it.
3. Enable `pg_cron` (**Database -> Extensions -> pg_cron**) and run the commented schedule block at the bottom of [001_init.sql](file:///e:/presentation%20deck/supabase/migrations/001_init.sql) in the SQL Editor:
   ```sql
   select cron.schedule(
     'stagedeck-cleanup-expired-sessions',
     '*/10 * * * *',
     $$select public.cleanup_expired_sessions();$$
   );
   ```
4. Deploy both Edge Functions (`SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY` are injected automatically by Supabase):
   ```bash
   supabase functions deploy end-session --no-verify-jwt
   supabase functions deploy get-slide-urls --no-verify-jwt
   ```

---

## 2. Web Stage Viewer (`/web-viewer/` — Vercel)

### Local Development
```bash
cd web-viewer
cp .env.example .env
# Edit .env with your VITE_SUPABASE_URL and VITE_SUPABASE_ANON_KEY
npm install
npm test
npm run dev
```

### Production Deployment (Vercel)
1. Import the repository in Vercel and set **Root Directory** to `web-viewer`.
2. Framework preset: **Vite** (`npm run build`, output `dist`).
3. Add environment variables in Vercel Project Settings:
   - `VITE_SUPABASE_URL`
   - `VITE_SUPABASE_ANON_KEY`
4. Deploy. [vercel.json](file:///e:/presentation%20deck/web-viewer/vercel.json) configures SPA routing and `Cache-Control: no-store`.

---

## 3. Android Controller App (`/android-controller/`)

### Prerequisites
- Android Studio Ladybug / Meerkat (or JDK 17–21 + Android SDK Platform 35, minSdk 26).

### Configuration (`local.properties`)
1. Open `/android-controller/` in Android Studio (this populates `sdk.dir` in `local.properties` automatically), or copy [local.properties.example](file:///e:/presentation%20deck/android-controller/local.properties.example) to `android-controller/local.properties`.
2. Add your Supabase credentials to `android-controller/local.properties`:
   ```properties
   sdk.dir=C\:\\Users\\<YOU>\\AppData\\Local\\Android\\Sdk
   SUPABASE_URL=https://your-project-ref.supabase.co
   SUPABASE_ANON_KEY=your-supabase-anon-key
   ```
3. Sync Gradle and run the `app` configuration on an Android 8.0+ (API 26+) device.

### Presenter Controls on Stage
- **Volume Up / Down** hardware buttons advance/retreat slides silently (media volume bar suppressed).
- **Show / Hide Notes** toggles local per-slide talking points with `A-` / `A+` font scaling and inline editing.
- **End Session & Wipe Data** broadcasts `TERMINATE` to the guest browser, invokes `end-session` to delete slides from Supabase Storage, and wipes local cached WebP files and notes.
