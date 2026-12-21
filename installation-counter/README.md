# Privacy-Friendly Android Installation Counter

Stored at **`installation-counter/`** (outside `app/` and excluded from `settings.gradle.kts`, so it **does not affect your Android APK build or size** at all).

## What It Measures
- Counts **unique first app launches**, NOT APK downloads.
- Prevents duplicate registrations atomically via a D1 `UNIQUE (app_id, install_id)` constraint.
- Works across **multiple Android apps** using a single Worker & database (separated by `app_id`).
- Requires **zero login**, **zero ads**, **zero analytics SDKs**, and **zero extra Android dependencies**.

## Privacy Guarantees
The Android app sends **only** these 4 non-personal fields once per install:
```json
{
  "app_id": "com.aperture.app",
  "install_id": "550e8400-e29b-41d4-a716-446655440000",
  "app_version": "1.0.0",
  "version_code": 1
}
```
- **No** names, emails, phone numbers, accounts, IMEI, `ANDROID_ID`, Advertising ID, or device models.
- **No** IP addresses stored in analytics tables, logs, or API responses.
- Rate limiting uses a **transient HMAC-SHA256 digest** salted per short time window, automatically deleted when the window expires.
- The dashboard and `/api/stats` **never expose `install_id`** or individual user records — only aggregated metrics and anonymized timestamps.

## Routes

| Route | Method | Access | Purpose |
| --- | --- | --- | --- |
| `/` | `GET` | Public UI (stats locked) | Dark responsive web dashboard |
| `/api/health` | `GET` | Public | Health check & config status |
| `/api/install` | `POST` | Public (rate-limited) | One-time idempotent install registration |
| `/api/auth/login` | `POST` | Public (rate-limited) | Verify `ADMIN_PASSWORD`, issue short-lived Bearer token |
| `/api/auth/logout` | `POST` | Public | Stateless sign-out ack |
| `/api/stats` | `GET` | Protected (`Bearer`) | Aggregated counts, per-app, versions, 14-day trend, recent 20 |

## Folder Structure

```text
installation-counter/
├── android/
│   ├── InstallationTracker.kt   # Drop-in Hilt/OkHttp/DataStore tracker for Aperture
│   └── IntegrationGuide.md      # Exact 2-file integration steps for Aperture
├── cloudflare/
│   ├── src/
│   │   ├── index.ts             # Worker API routes, validation, D1 queries, auth, rate limits
│   │   └── dashboard.ts         # Built-in responsive dark-mode web dashboard
│   ├── schema.sql               # D1 SQLite schema & indexes
│   ├── wrangler.toml            # Worker config & D1 binding
│   ├── package.json             # Wrangler & TypeScript scripts
│   ├── tsconfig.json            # Strict TypeScript config
│   └── .dev.vars.example        # Template for local dev secrets
├── README.md                    # This overview
└── SETUP.md                     # Step-by-step setup (Android tablet friendly)
```

## Quick Links
- Read [SETUP.md](./SETUP.md) for Cloudflare account creation, D1 setup, deployment, dashboard login, testing, and troubleshooting.
- Read [android/IntegrationGuide.md](./android/IntegrationGuide.md) for wiring `InstallationTracker.kt` into Aperture.
