# Complete Setup Guide (Android Tablet Friendly)

This guide walks you through every step from zero to a live **Cloudflare Worker + D1 + Web Dashboard** and connected **Aperture Android APK**.

Steps are labeled clearly:
- **[Browser — Tablet OK]**: Works directly in Chrome/Brave on your Android tablet (no PC needed).
- **[Terminal — PC or Termux]**: Requires a terminal with Node.js/npm (desktop PC, laptop, GitHub Codespaces, or Termux on Android).

---

## 1. Create a Free Cloudflare Account
**[Browser — Tablet OK]**
1. Open [https://dash.cloudflare.com/sign-up](https://dash.cloudflare.com/sign-up) on your tablet.
2. Sign up with your email and verify it (no credit card required for free tier).

---

## 2. Create the D1 Database
**[Browser — Tablet OK]**
1. Go to **Storage & Databases → D1 SQL Database**.
2. Tap **Create**, name it **`install-counter-db`**, and tap **Create**.
3. Copy the **Database ID** shown on the overview page.

---

## 3. Initialize the Database Schema (`schema.sql`)
**[Browser — Tablet OK]**
1. Inside **`install-counter-db`**, open the **Console** tab.
2. Copy the contents of `installation-counter/cloudflare/schema.sql`, paste into the SQL box, and tap **Execute**.
3. Confirm `installations` and `rate_limit_buckets` tables are created.

---

## 4. Deploy the Cloudflare Worker

### Option A: Browser-Only via GitHub + Cloudflare **[Browser — Tablet OK]** *(Recommended on Tablet)*
1. Create a **private GitHub repository** (e.g. `aperture-install-counter`).
2. Upload the contents of `installation-counter/cloudflare/` (`src/index.ts`, `src/dashboard.ts`, `schema.sql`, `wrangler.toml`, `package.json`, `tsconfig.json`). Do **NOT** upload `.dev.vars`.
3. In `wrangler.toml`, replace `REPLACE_WITH_YOUR_D1_DATABASE_ID` with your real Database ID from Step 2.
4. In Cloudflare Dashboard, go to **Workers & Pages → Create → Connect to Git**, select the repo, leave **Build command** blank, set **Deploy command** to `npx wrangler deploy`, and tap **Save and Deploy**.

### Option B: Wrangler CLI **[Terminal — PC or Termux]**
```bash
cd installation-counter/cloudflare
npm install
npx wrangler login
# Replace database_id in wrangler.toml with your D1 database ID
npm run typecheck
npm run db:init:remote
npx wrangler secret put ADMIN_PASSWORD
npx wrangler secret put SESSION_SECRET
npm run deploy
```

---

## 5. Configure D1 Binding & Secrets (Admin Access)
**[Browser — Tablet OK]**
1. Go to **Workers & Pages → aperture-install-counter → Settings → Bindings** and verify **`DB`** points to **`install-counter-db`**.
2. Go to **Settings → Variables and Secrets → Add**:
   - **Secret** `ADMIN_PASSWORD`: strong password (12+ chars)
   - **Secret** `SESSION_SECRET`: random 32+ char string
   - **Optional Text** `ALLOWED_APP_IDS`: `com.aperture.app` (comma-separated for multiple apps; blank allows any valid package ID)
3. Redeploy if prompted.

Never put `ADMIN_PASSWORD` or `SESSION_SECRET` in your Android app or GitHub.

---

## 6. Integrate into Android
Follow `installation-counter/android/IntegrationGuide.md`:
1. Copy `installation-counter/android/InstallationTracker.kt` to `app/src/main/java/com/aperture/app/data/analytics/InstallationTracker.kt`.
2. Set `InstallCounterConfig.WORKER_BASE_URL` to your `https://...workers.dev` URL (no trailing slash).
3. Call `installationTracker.startTracking()` in `ApertureApp.onCreate()` and `installationTracker.retryIfPending()` in `MainActivity.onStart()`.

---

## 7. Verify Health, Build APK & Test
1. Open `https://YOUR-WORKER.workers.dev/api/health` and confirm `"ok": true` and `"admin_configured": true`.
2. Build your APK as usual (`.github/workflows/build.yml` or `./gradlew assembleDebug`).
3. Launch on device and check **Settings → Diagnostics → App & Crash Logs** for:
   `[INFO/InstallationTracker] Installation registered (HTTP 201).`
4. Reopen the app — count stays unchanged. Clear app data while in Airplane Mode, open, then turn internet back on — it retries and registers automatically.

---

## 8. View Dashboard & API Stats
- **Dashboard [Browser — Tablet OK]**: Open `https://YOUR-WORKER.workers.dev/`, enter `ADMIN_PASSWORD`, tap **Unlock Dashboard**. Includes total installs, 24h/7d/30d, per-app breakdown, version distribution, 14-day chart, anonymized recent activity, manual refresh, and auto-refresh (`Off`/`30s`/`60s`).
- **CLI API [Terminal]**:
  ```bash
  curl -sS -H "Authorization: Bearer YOUR_ADMIN_PASSWORD" \
    "https://YOUR-WORKER.workers.dev/api/stats"
  ```

---

## 9. Duplicate Protection Test via curl **[Terminal — PC or Termux]**
```bash
# First call -> HTTP 201 ("registered")
curl -i -X POST "https://YOUR-WORKER.workers.dev/api/install" \
  -H "Content-Type: application/json" \
  -d '{"app_id":"com.aperture.app","install_id":"550e8400-e29b-41d4-a716-446655440000","app_version":"1.0.0","version_code":1}'

# Second call -> HTTP 200 ("already_registered")
curl -i -X POST "https://YOUR-WORKER.workers.dev/api/install" \
  -H "Content-Type: application/json" \
  -d '{"app_id":"com.aperture.app","install_id":"550e8400-e29b-41d4-a716-446655440000","app_version":"1.0.0","version_code":1}'
```

---

## 10. Troubleshooting
- **HTTP 503 (`ADMIN_PASSWORD secret is not configured`)**: Add the encrypted `ADMIN_PASSWORD` secret in Cloudflare Worker settings and redeploy.
- **HTTP 500 on `/api/install`**: Check that the D1 binding is named exactly `DB` and `schema.sql` has been executed.
- **HTTP 403 on `/api/install`**: Add `com.aperture.app` to `ALLOWED_APP_IDS` or leave it blank.
- **Logs say `WORKER_BASE_URL is blank or not HTTPS`**: Paste your `https://...workers.dev` URL in `InstallCounterConfig`.
- **Reinstall didn't count**: Clear app data or exclude `aperture_install_counter.preferences_pb` from Android Auto Backup.
- **HTTP 429**: Wait for the rate-limit window (60s for installs, 15m for logins) or adjust the env vars in `wrangler.toml`.
