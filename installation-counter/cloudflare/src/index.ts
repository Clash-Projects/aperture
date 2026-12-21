import { renderDashboardHtml } from "./dashboard";

export interface Env {
  DB: D1Database;
  /** Required secret set in Cloudflare Dashboard or via `wrangler secret put ADMIN_PASSWORD` */
  ADMIN_PASSWORD?: string;
  /** Optional secret used to sign session tokens and salt transient rate-limit hashes */
  SESSION_SECRET?: string;
  /** Optional comma-separated Android package IDs allowed to register installations */
  ALLOWED_APP_IDS?: string;
  /** Max installation requests per transient hashed bucket per 60s window */
  MAX_INSTALLS_PER_WINDOW?: string;
  /** Max login attempts per transient hashed bucket per 15m window */
  MAX_LOGIN_ATTEMPTS_PER_WINDOW?: string;
  /** Session token TTL in seconds (default 3600 = 1 hour) */
  SESSION_TTL_SECONDS?: string;
}

interface InstallPayload {
  app_id: string;
  install_id: string;
  app_version: string;
  version_code: number | null;
}

interface SessionTokenPayload {
  sub: "admin";
  iat: number;
  exp: number;
}

const APP_ID_REGEX = /^[a-zA-Z0-9._-]{3,100}$/;
const UUID_V4_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const APP_VERSION_REGEX = /^[a-zA-Z0-9._+-]{1,32}$/;

const MAX_BODY_BYTES = 2048;
const encoder = new TextEncoder();
const decoder = new TextDecoder();

const memoryBuckets = new Map<string, { count: number; expiresAt: number }>();

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    const path = normalizePath(url.pathname);
    const method = request.method.toUpperCase();

    try {
      if (path === "/" && (method === "GET" || method === "HEAD")) {
        const nonce = generateRandomHex(16);
        const headers = buildSecurityHeaders({
          "Content-Type": "text/html; charset=utf-8",
          "Cache-Control": "no-store",
          "Content-Security-Policy":
            `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'self' data:; base-uri 'none'; form-action 'self'; frame-ancestors 'none'`,
        });
        return new Response(method === "HEAD" ? null : renderDashboardHtml(nonce), {
          status: 200,
          headers,
        });
      }

      if (path === "/api/health" && method === "GET") {
        return jsonResponse(
          {
            ok: true,
            service: "aperture-install-counter",
            admin_configured: Boolean(env.ADMIN_PASSWORD && env.ADMIN_PASSWORD.trim().length > 0),
            timestamp: new Date().toISOString(),
          },
          200,
        );
      }

      if (path === "/api/install") {
        if (method !== "POST") {
          return jsonResponse({ ok: false, error: "Method not allowed" }, 405, { Allow: "POST" });
        }
        return await handleInstall(request, env, ctx);
      }

      if (path === "/api/auth/login") {
        if (method !== "POST") {
          return jsonResponse({ ok: false, error: "Method not allowed" }, 405, { Allow: "POST" });
        }
        return await handleAdminLogin(request, env, ctx);
      }

      if (path === "/api/auth/logout") {
        if (method !== "POST") {
          return jsonResponse({ ok: false, error: "Method not allowed" }, 405, { Allow: "POST" });
        }
        return jsonResponse({ ok: true }, 200);
      }

      if (path === "/api/stats") {
        if (method !== "GET") {
          return jsonResponse({ ok: false, error: "Method not allowed" }, 405, { Allow: "GET" });
        }
        return await handleStats(request, env, url);
      }

      return jsonResponse({ ok: false, error: "Not found" }, 404);
    } catch (error) {
      console.error("Worker unhandled error:", error instanceof Error ? error.message : "unknown");
      return jsonResponse({ ok: false, error: "Internal server error" }, 500);
    }
  },
};

function normalizePath(rawPath: string): string {
  if (rawPath.length > 1 && rawPath.endsWith("/")) {
    return rawPath.slice(0, -1);
  }
  return rawPath || "/";
}

function buildSecurityHeaders(extra: Record<string, string> = {}): Headers {
  const headers = new Headers(extra);
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Referrer-Policy", "no-referrer");
  headers.set("X-Frame-Options", "DENY");
  headers.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
  return headers;
}

function jsonResponse(
  body: Record<string, unknown>,
  status: number,
  extraHeaders: Record<string, string> = {},
): Response {
  const headers = buildSecurityHeaders({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    ...extraHeaders,
  });
  return new Response(JSON.stringify(body), { status, headers });
}

function generateRandomHex(byteCount: number): string {
  const bytes = new Uint8Array(byteCount);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function base64UrlEncode(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlDecode(str: string): Uint8Array | null {
  try {
    const padded = str.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((str.length + 3) % 4);
    const binary = atob(padded);
    const out = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) {
      out[i] = binary.charCodeAt(i);
    }
    return out;
  } catch {
    return null;
  }
}

async function sha256Bytes(input: string): Promise<Uint8Array> {
  const buf = await crypto.subtle.digest("SHA-256", encoder.encode(input));
  return new Uint8Array(buf);
}

async function timingSafeStringEqual(a: string, b: string): Promise<boolean> {
  const [hashA, hashB] = await Promise.all([sha256Bytes(a), sha256Bytes(b)]);
  let diff = 0;
  for (let i = 0; i < hashA.length; i++) {
    diff |= hashA[i] ^ hashB[i];
  }
  return diff === 0;
}

function getSigningSecret(env: Env): string | null {
  if (env.SESSION_SECRET && env.SESSION_SECRET.trim().length >= 16) {
    return env.SESSION_SECRET.trim();
  }
  if (env.ADMIN_PASSWORD && env.ADMIN_PASSWORD.trim().length > 0) {
    return `install-counter-session-v1:${env.ADMIN_PASSWORD.trim()}`;
  }
  return null;
}

async function signHmac(message: string, secret: string): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, encoder.encode(message));
  return new Uint8Array(sig);
}

async function issueSessionToken(env: Env): Promise<{ token: string; expiresIn: number }> {
  const secret = getSigningSecret(env);
  if (!secret) {
    throw new Error("Admin credentials not configured");
  }
  const ttlRaw = parseInt(env.SESSION_TTL_SECONDS || "3600", 10);
  const expiresIn = Number.isFinite(ttlRaw) ? Math.min(Math.max(ttlRaw, 300), 86400) : 3600;
  const now = Math.floor(Date.now() / 1000);
  const payload: SessionTokenPayload = {
    sub: "admin",
    iat: now,
    exp: now + expiresIn,
  };
  const encodedPayload = base64UrlEncode(encoder.encode(JSON.stringify(payload)));
  const sigBytes = await signHmac(encodedPayload, secret);
  return {
    token: `${encodedPayload}.${base64UrlEncode(sigBytes)}`,
    expiresIn,
  };
}

async function verifySessionToken(token: string, env: Env): Promise<boolean> {
  const secret = getSigningSecret(env);
  if (!secret) return false;
  const parts = token.split(".");
  if (parts.length !== 2) return false;
  const [encodedPayload, encodedSig] = parts;
  if (!encodedPayload || !encodedSig) return false;

  const expectedSig = base64UrlEncode(await signHmac(encodedPayload, secret));
  if (!(await timingSafeStringEqual(encodedSig, expectedSig))) {
    return false;
  }

  const payloadBytes = base64UrlDecode(encodedPayload);
  if (!payloadBytes) return false;

  try {
    const parsed = JSON.parse(decoder.decode(payloadBytes)) as Partial<SessionTokenPayload>;
    const now = Math.floor(Date.now() / 1000);
    return parsed.sub === "admin" && typeof parsed.exp === "number" && parsed.exp > now;
  } catch {
    return false;
  }
}

async function isAuthorizedAdmin(request: Request, env: Env): Promise<boolean> {
  const configuredPassword = env.ADMIN_PASSWORD?.trim();
  if (!configuredPassword) return false;

  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) return false;
  const token = authHeader.slice(7).trim();
  if (!token) return false;

  if (await verifySessionToken(token, env)) {
    return true;
  }

  return await timingSafeStringEqual(token, configuredPassword);
}

async function checkRateLimit(
  request: Request,
  env: Env,
  ctx: ExecutionContext,
  scope: "install" | "login",
  windowSeconds: number,
  maxRequests: number,
): Promise<boolean> {
  const nowSec = Math.floor(Date.now() / 1000);
  const windowId = Math.floor(nowSec / windowSeconds);
  const expiresAt = (windowId + 1) * windowSeconds;

  const cfClient = request.headers.get("CF-Connecting-IP") || "unknown";
  const secret = env.SESSION_SECRET?.trim() || env.ADMIN_PASSWORD?.trim() || "install-counter-ephemeral";
  const digest = await signHmac(`${scope}:${windowId}:${cfClient}`, secret);
  const bucketKey = `${scope}:${base64UrlEncode(digest).slice(0, 24)}`;

  const mem = memoryBuckets.get(bucketKey);
  if (mem && mem.expiresAt > nowSec) {
    mem.count += 1;
    if (mem.count > maxRequests) return false;
  } else {
    memoryBuckets.set(bucketKey, { count: 1, expiresAt });
    if (memoryBuckets.size > 500) {
      for (const [k, v] of memoryBuckets.entries()) {
        if (v.expiresAt <= nowSec) memoryBuckets.delete(k);
      }
    }
  }

  try {
    const row = await env.DB.prepare(
      `INSERT INTO rate_limit_buckets (bucket_key, request_count, expires_at)
       VALUES (?, 1, ?)
       ON CONFLICT(bucket_key) DO UPDATE SET request_count = request_count + 1
       RETURNING request_count`,
    )
      .bind(bucketKey, expiresAt)
      .first<{ request_count: number }>();

    ctx.waitUntil(
      env.DB.prepare("DELETE FROM rate_limit_buckets WHERE expires_at <= ?")
        .bind(nowSec)
        .run()
        .catch(() => {}),
    );

    if (row && row.request_count > maxRequests) {
      return false;
    }
  } catch {
    // Fall back to in-isolate memory limiter if table is not initialized yet
  }

  return true;
}

async function readJsonBody(request: Request): Promise<Record<string, unknown> | null> {
  const contentType = (request.headers.get("Content-Type") || "").toLowerCase();
  if (!contentType.includes("application/json")) return null;

  const contentLengthHeader = request.headers.get("Content-Length");
  if (contentLengthHeader) {
    const declared = parseInt(contentLengthHeader, 10);
    if (Number.isFinite(declared) && declared > MAX_BODY_BYTES) return null;
  }

  const rawText = await request.text();
  if (rawText.length === 0 || rawText.length > MAX_BODY_BYTES) return null;

  try {
    const parsed: unknown = JSON.parse(rawText);
    if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) return null;
    return parsed as Record<string, unknown>;
  } catch {
    return null;
  }
}

function parseAllowedAppIds(env: Env): Set<string> | null {
  const raw = (env.ALLOWED_APP_IDS || "").trim();
  if (!raw) return null;
  const list = raw
    .split(",")
    .map((s) => s.trim())
    .filter((s) => APP_ID_REGEX.test(s));
  return list.length > 0 ? new Set(list) : null;
}

function validateInstallPayload(raw: Record<string, unknown>): InstallPayload | null {
  const appId = typeof raw.app_id === "string" ? raw.app_id.trim() : "";
  const installId = typeof raw.install_id === "string" ? raw.install_id.trim().toLowerCase() : "";
  const appVersion = typeof raw.app_version === "string" ? raw.app_version.trim() : "";

  if (!APP_ID_REGEX.test(appId)) return null;
  if (!UUID_V4_REGEX.test(installId)) return null;
  if (!APP_VERSION_REGEX.test(appVersion)) return null;

  let versionCode: number | null = null;
  if (raw.version_code !== undefined && raw.version_code !== null) {
    if (
      typeof raw.version_code !== "number" ||
      !Number.isInteger(raw.version_code) ||
      raw.version_code < 1 ||
      raw.version_code > 2_147_483_647
    ) {
      return null;
    }
    versionCode = raw.version_code;
  }

  return { app_id: appId, install_id: installId, app_version: appVersion, version_code: versionCode };
}

async function handleInstall(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const maxPerMin = parseInt(env.MAX_INSTALLS_PER_WINDOW || "12", 10);
  const allowed = await checkRateLimit(
    request,
    env,
    ctx,
    "install",
    60,
    Number.isFinite(maxPerMin) && maxPerMin > 0 ? maxPerMin : 12,
  );
  if (!allowed) {
    return jsonResponse({ ok: false, error: "Too many requests" }, 429, { "Retry-After": "60" });
  }

  const rawBody = await readJsonBody(request);
  if (!rawBody) {
    return jsonResponse({ ok: false, error: "Invalid JSON body" }, 400);
  }

  const payload = validateInstallPayload(rawBody);
  if (!payload) {
    return jsonResponse(
      { ok: false, error: "Invalid app_id, install_id (UUID v4 required), app_version, or version_code" },
      400,
    );
  }

  const allowlist = parseAllowedAppIds(env);
  if (allowlist && !allowlist.has(payload.app_id)) {
    return jsonResponse({ ok: false, error: "App identifier is not allowed" }, 403);
  }

  const result = await env.DB.prepare(
    `INSERT OR IGNORE INTO installations (app_id, install_id, app_version, version_code)
     VALUES (?, ?, ?, ?)`,
  )
    .bind(payload.app_id, payload.install_id, payload.app_version, payload.version_code)
    .run();

  const inserted = (result.meta?.changes ?? 0) > 0;
  return jsonResponse(
    {
      ok: true,
      status: inserted ? "registered" : "already_registered",
      app_id: payload.app_id,
    },
    inserted ? 201 : 200,
  );
}

async function handleAdminLogin(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const configuredPassword = env.ADMIN_PASSWORD?.trim();
  if (!configuredPassword) {
    return jsonResponse(
      { ok: false, error: "ADMIN_PASSWORD secret is not configured in Cloudflare Worker settings." },
      503,
    );
  }

  const maxAttempts = parseInt(env.MAX_LOGIN_ATTEMPTS_PER_WINDOW || "8", 10);
  const allowed = await checkRateLimit(
    request,
    env,
    ctx,
    "login",
    900,
    Number.isFinite(maxAttempts) && maxAttempts > 0 ? maxAttempts : 8,
  );
  if (!allowed) {
    return jsonResponse(
      { ok: false, error: "Too many login attempts. Try again in 15 minutes." },
      429,
      { "Retry-After": "900" },
    );
  }

  const rawBody = await readJsonBody(request);
  const candidate = typeof rawBody?.password === "string" ? rawBody.password : "";
  if (!candidate) {
    return jsonResponse({ ok: false, error: "Password is required." }, 400);
  }

  const valid = await timingSafeStringEqual(candidate, configuredPassword);
  if (!valid) {
    return jsonResponse({ ok: false, error: "Incorrect admin password." }, 401);
  }

  const session = await issueSessionToken(env);
  return jsonResponse(
    {
      ok: true,
      token: session.token,
      expires_in: session.expiresIn,
    },
    200,
  );
}

async function handleStats(request: Request, env: Env, url: URL): Promise<Response> {
  if (!env.ADMIN_PASSWORD?.trim()) {
    return jsonResponse(
      { ok: false, error: "ADMIN_PASSWORD secret is not configured in Cloudflare Worker settings." },
      503,
    );
  }

  if (!(await isAuthorizedAdmin(request, env))) {
    return jsonResponse({ ok: false, error: "Unauthorized" }, 401, { "WWW-Authenticate": "Bearer" });
  }

  const rawFilter = url.searchParams.get("app_id")?.trim() || "";
  if (rawFilter && !APP_ID_REGEX.test(rawFilter)) {
    return jsonResponse({ ok: false, error: "Invalid app_id filter" }, 400);
  }
  const hasFilter = rawFilter.length > 0;

  const summaryStmt = hasFilter
    ? env.DB.prepare(
        `SELECT
           COUNT(*) AS total,
           SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-1 day') THEN 1 ELSE 0 END) AS today,
           SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-7 days') THEN 1 ELSE 0 END) AS last_7d,
           SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-30 days') THEN 1 ELSE 0 END) AS last_30d
         FROM installations
         WHERE app_id = ?`,
      ).bind(rawFilter)
    : env.DB.prepare(
        `SELECT
           COUNT(*) AS total,
           SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-1 day') THEN 1 ELSE 0 END) AS today,
           SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-7 days') THEN 1 ELSE 0 END) AS last_7d,
           SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-30 days') THEN 1 ELSE 0 END) AS last_30d
         FROM installations`,
      );

  const allAppsStmt = env.DB.prepare(
    `SELECT
       app_id,
       COUNT(*) AS total,
       SUM(CASE WHEN installed_at >= strftime('%Y-%m-%dT%H:%M:%SZ', 'now', '-1 day') THEN 1 ELSE 0 END) AS today,
       MAX(installed_at) AS latest_install_at
     FROM installations
     GROUP BY app_id
     ORDER BY total DESC, app_id ASC`,
  );

  const versionsStmt = hasFilter
    ? env.DB.prepare(
        `SELECT app_id, app_version, version_code, COUNT(*) AS count
         FROM installations
         WHERE app_id = ?
         GROUP BY app_id, app_version, version_code
         ORDER BY count DESC, version_code DESC, app_version DESC
         LIMIT 50`,
      ).bind(rawFilter)
    : env.DB.prepare(
        `SELECT app_id, app_version, version_code, COUNT(*) AS count
         FROM installations
         GROUP BY app_id, app_version, version_code
         ORDER BY count DESC, version_code DESC, app_version DESC
         LIMIT 50`,
      );

  const dailyTrendStmt = hasFilter
    ? env.DB.prepare(
        `SELECT substr(installed_at, 1, 10) AS day, COUNT(*) AS count
         FROM installations
         WHERE app_id = ?
           AND installed_at >= strftime('%Y-%m-%dT00:00:00Z', 'now', '-13 days')
         GROUP BY day
         ORDER BY day ASC`,
      ).bind(rawFilter)
    : env.DB.prepare(
        `SELECT substr(installed_at, 1, 10) AS day, COUNT(*) AS count
         FROM installations
         WHERE installed_at >= strftime('%Y-%m-%dT00:00:00Z', 'now', '-13 days')
         GROUP BY day
         ORDER BY day ASC`,
      );

  const recentStmt = hasFilter
    ? env.DB.prepare(
        `SELECT app_id, app_version, version_code, installed_at
         FROM installations
         WHERE app_id = ?
         ORDER BY installed_at DESC, id DESC
         LIMIT 20`,
      ).bind(rawFilter)
    : env.DB.prepare(
        `SELECT app_id, app_version, version_code, installed_at
         FROM installations
         ORDER BY installed_at DESC, id DESC
         LIMIT 20`,
      );

  const [summaryRow, allAppsRes, versionsRes, dailyRes, recentRes] = await Promise.all([
    summaryStmt.first<{
      total: number;
      today: number | null;
      last_7d: number | null;
      last_30d: number | null;
    }>(),
    allAppsStmt.all<{ app_id: string; total: number; today: number | null; latest_install_at: string | null }>(),
    versionsStmt.all<{ app_id: string; app_version: string; version_code: number | null; count: number }>(),
    dailyTrendStmt.all<{ day: string; count: number }>(),
    recentStmt.all<{ app_id: string; app_version: string; version_code: number | null; installed_at: string }>(),
  ]);

  const total = summaryRow?.total ?? 0;
  const allApps = (allAppsRes.results ?? []).map((row) => ({
    app_id: row.app_id,
    total: row.total,
    today: row.today ?? 0,
    latest_install_at: row.latest_install_at,
  }));

  const filteredApps = hasFilter ? allApps.filter((row) => row.app_id === rawFilter) : allApps;

  const versions = (versionsRes.results ?? []).map((row) => ({
    app_id: row.app_id,
    app_version: row.app_version,
    version_code: row.version_code,
    count: row.count,
    percentage: total > 0 ? Math.round((row.count / total) * 1000) / 10 : 0,
  }));

  const dayCounts = new Map<string, number>();
  for (const row of dailyRes.results ?? []) {
    dayCounts.set(row.day, row.count);
  }
  const dailyTrend: Array<{ day: string; count: number }> = [];
  const todayUtc = new Date();
  for (let offset = 13; offset >= 0; offset--) {
    const d = new Date(Date.UTC(todayUtc.getUTCFullYear(), todayUtc.getUTCMonth(), todayUtc.getUTCDate() - offset));
    const dayKey = d.toISOString().slice(0, 10);
    dailyTrend.push({ day: dayKey, count: dayCounts.get(dayKey) ?? 0 });
  }

  return jsonResponse(
    {
      ok: true,
      filter_app_id: hasFilter ? rawFilter : null,
      total_installations: total,
      installations_today: summaryRow?.today ?? 0,
      installations_7d: summaryRow?.last_7d ?? 0,
      installations_30d: summaryRow?.last_30d ?? 0,
      apps: filteredApps,
      all_apps: allApps,
      versions,
      daily_trend: dailyTrend,
      recent_activity: recentRes.results ?? [],
      generated_at: new Date().toISOString(),
    },
    200,
  );
}
