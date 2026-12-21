-- Privacy-Friendly Android Installation Counter — Cloudflare D1 Schema
-- Run this once when initializing your D1 database.
-- No IP addresses, emails, names, device IDs, or personal data are stored.

CREATE TABLE IF NOT EXISTS installations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL CHECK (length(app_id) BETWEEN 3 AND 100),
    install_id TEXT NOT NULL CHECK (length(install_id) = 36),
    app_version TEXT NOT NULL CHECK (length(app_version) BETWEEN 1 AND 32),
    version_code INTEGER CHECK (version_code IS NULL OR version_code >= 1),
    installed_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    UNIQUE (app_id, install_id)
);

-- Indexes for fast aggregated statistics queries
CREATE INDEX IF NOT EXISTS idx_installations_app_id
    ON installations (app_id);

CREATE INDEX IF NOT EXISTS idx_installations_app_version
    ON installations (app_id, app_version);

CREATE INDEX IF NOT EXISTS idx_installations_installed_at
    ON installations (installed_at DESC);

-- Short-lived, non-personal rate-limiting counters.
-- Keys are HMAC-SHA256 digests salted with the current window bucket and server secret.
-- Expired rows are automatically pruned and never linked to installation records.
CREATE TABLE IF NOT EXISTS rate_limit_buckets (
    bucket_key TEXT PRIMARY KEY,
    request_count INTEGER NOT NULL DEFAULT 1,
    expires_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_rate_limit_expires
    ON rate_limit_buckets (expires_at);
