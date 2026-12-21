/**
 * Built-in Privacy-Friendly Installation Counter Web Dashboard.
 *
 * Security guarantees:
 * - No admin password or secrets are ever embedded in HTML or JavaScript.
 * - No statistics are embedded in the initial HTML; stats are loaded only after login.
 * - Session token lives exclusively in JavaScript memory (never localStorage/sessionStorage).
 * - All dynamic values are rendered via textContent / createElement (never innerHTML).
 * - Inline script is protected by a per-request cryptographic CSP nonce.
 */
export function renderDashboardHtml(nonce: string): string {
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
  <meta name="theme-color" content="#050507" />
  <meta name="robots" content="noindex, nofollow" />
  <title>Install Analytics — Privacy Counter</title>
  <style>
    :root {
      --bg: #050507;
      --surface: #0d0e13;
      --surface-elevated: #14161e;
      --surface-hover: #1a1d27;
      --border: rgba(255, 255, 255, 0.08);
      --border-strong: rgba(255, 255, 255, 0.16);
      --text-primary: #f5f7fa;
      --text-secondary: #a1a8b8;
      --text-muted: #6e7688;
      --accent: #ffffff;
      --green: #34d399;
      --red: #f87171;
      --red-soft: rgba(248, 113, 113, 0.12);
      --radius-lg: 20px;
      --radius-md: 14px;
      --radius-sm: 10px;
      --font: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, "Helvetica Neue", Arial, sans-serif;
      --mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace;
    }

    *, *::before, *::after {
      box-sizing: border-box;
    }

    html, body {
      margin: 0;
      padding: 0;
      min-height: 100%;
      background: radial-gradient(circle at 50% -10%, rgba(255, 255, 255, 0.055), transparent 45%), var(--bg);
      color: var(--text-primary);
      font-family: var(--font);
      -webkit-font-smoothing: antialiased;
      line-height: 1.5;
    }

    .hidden {
      display: none !important;
    }

    .shell {
      max-width: 1120px;
      margin: 0 auto;
      padding: 20px 16px 48px;
    }

    @media (min-width: 720px) {
      .shell {
        padding: 28px 28px 56px;
      }
    }

    .auth-wrap {
      min-height: calc(100vh - 64px);
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 24px 0;
    }

    .auth-card {
      width: 100%;
      max-width: 400px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius-lg);
      padding: 28px 24px;
      box-shadow: 0 24px 60px rgba(0, 0, 0, 0.55);
    }

    .brand-row {
      display: flex;
      align-items: center;
      gap: 12px;
      margin-bottom: 18px;
    }

    .brand-mark {
      width: 40px;
      height: 40px;
      border-radius: 12px;
      background: var(--surface-elevated);
      border: 1px solid var(--border-strong);
      display: grid;
      place-items: center;
      flex-shrink: 0;
    }

    .brand-title {
      font-size: 1.05rem;
      font-weight: 700;
      letter-spacing: -0.02em;
      margin: 0;
    }

    .brand-subtitle {
      font-size: 0.78rem;
      color: var(--text-muted);
      margin: 2px 0 0;
    }

    .auth-desc {
      font-size: 0.9rem;
      color: var(--text-secondary);
      margin: 0 0 20px;
    }

    .field-label {
      display: block;
      font-size: 0.78rem;
      font-weight: 600;
      color: var(--text-secondary);
      margin-bottom: 8px;
      letter-spacing: 0.02em;
    }

    .input-row {
      position: relative;
      display: flex;
      align-items: center;
    }

    .text-input {
      width: 100%;
      min-height: 48px;
      background: var(--bg);
      border: 1px solid var(--border-strong);
      border-radius: var(--radius-md);
      color: var(--text-primary);
      font-family: var(--font);
      font-size: 0.95rem;
      padding: 0 56px 0 14px;
      outline: none;
      transition: border-color 0.15s ease;
    }

    .text-input:focus {
      border-color: var(--accent);
    }

    .pw-toggle {
      position: absolute;
      right: 6px;
      min-width: 44px;
      min-height: 36px;
      background: transparent;
      border: none;
      color: var(--text-secondary);
      font-size: 0.76rem;
      font-weight: 600;
      cursor: pointer;
      border-radius: 8px;
    }

    .pw-toggle:hover {
      background: var(--surface-hover);
      color: var(--text-primary);
    }

    .btn-primary {
      width: 100%;
      min-height: 48px;
      margin-top: 14px;
      background: var(--accent);
      color: #050507;
      border: none;
      border-radius: var(--radius-md);
      font-family: var(--font);
      font-size: 0.94rem;
      font-weight: 700;
      cursor: pointer;
      transition: opacity 0.15s ease, transform 0.1s ease;
    }

    .btn-primary:hover {
      opacity: 0.92;
    }

    .btn-primary:active {
      transform: scale(0.99);
    }

    .btn-primary:disabled {
      opacity: 0.5;
      cursor: not-allowed;
    }

    .alert-error {
      margin-top: 14px;
      padding: 11px 14px;
      border-radius: var(--radius-sm);
      background: var(--red-soft);
      border: 1px solid rgba(248, 113, 113, 0.25);
      color: var(--red);
      font-size: 0.84rem;
    }

    .privacy-note {
      margin-top: 20px;
      padding-top: 16px;
      border-top: 1px solid var(--border);
      font-size: 0.76rem;
      color: var(--text-muted);
      display: flex;
      align-items: center;
      gap: 8px;
    }

    .topbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 14px;
      margin-bottom: 20px;
    }

    .topbar-left {
      display: flex;
      align-items: center;
      gap: 12px;
    }

    .topbar-actions {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }

    .pill-btn, .select-pill {
      min-height: 44px;
      padding: 0 14px;
      border-radius: 12px;
      background: var(--surface);
      border: 1px solid var(--border);
      color: var(--text-primary);
      font-family: var(--font);
      font-size: 0.84rem;
      font-weight: 600;
      display: inline-flex;
      align-items: center;
      gap: 8px;
      cursor: pointer;
      transition: background 0.15s ease, border-color 0.15s ease;
    }

    .pill-btn:hover, .select-pill:hover {
      background: var(--surface-hover);
      border-color: var(--border-strong);
    }

    .pill-btn.danger {
      color: var(--text-secondary);
    }

    .pill-btn.danger:hover {
      color: var(--red);
      border-color: rgba(248, 113, 113, 0.35);
    }

    .select-pill {
      appearance: none;
      -webkit-appearance: none;
      padding-right: 14px;
    }

    .status-strip {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      margin-bottom: 18px;
    }

    .status-badge {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      font-size: 0.78rem;
      color: var(--text-secondary);
    }

    .status-dot {
      width: 7px;
      height: 7px;
      border-radius: 999px;
      background: var(--green);
      box-shadow: 0 0 8px rgba(52, 211, 153, 0.65);
    }

    .app-filters {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }

    .filter-chip {
      min-height: 36px;
      padding: 0 12px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--border);
      color: var(--text-secondary);
      font-family: var(--mono);
      font-size: 0.75rem;
      cursor: pointer;
      transition: all 0.15s ease;
    }

    .filter-chip.active {
      background: var(--accent);
      color: #050507;
      border-color: var(--accent);
      font-weight: 700;
    }

    .kpi-grid {
      display: grid;
      grid-template-columns: 1fr;
      gap: 12px;
      margin-bottom: 16px;
    }

    @media (min-width: 600px) {
      .kpi-grid {
        grid-template-columns: repeat(2, minmax(0, 1fr));
      }
    }

    @media (min-width: 920px) {
      .kpi-grid {
        grid-template-columns: 1.4fr 1fr 1fr 1fr;
      }
    }

    .card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius-lg);
      padding: 20px;
    }

    .card-hero {
      background: linear-gradient(145deg, #13151d 0%, #0b0c10 100%);
      border-color: var(--border-strong);
    }

    .kpi-label {
      font-size: 0.78rem;
      font-weight: 600;
      text-transform: uppercase;
      letter-spacing: 0.06em;
      color: var(--text-muted);
      margin: 0 0 10px;
    }

    .kpi-value {
      font-family: var(--mono);
      font-variant-numeric: tabular-nums;
      font-size: 2rem;
      font-weight: 700;
      letter-spacing: -0.03em;
      margin: 0;
      color: var(--text-primary);
    }

    .card-hero .kpi-value {
      font-size: 2.6rem;
    }

    .kpi-meta {
      margin: 6px 0 0;
      font-size: 0.8rem;
      color: var(--text-secondary);
    }

    .panels-grid {
      display: grid;
      grid-template-columns: 1fr;
      gap: 14px;
      margin-bottom: 14px;
    }

    @media (min-width: 860px) {
      .panels-grid {
        grid-template-columns: repeat(2, minmax(0, 1fr));
      }
    }

    .card-title-row {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      margin-bottom: 16px;
    }

    .card-title {
      font-size: 0.96rem;
      font-weight: 700;
      letter-spacing: -0.01em;
      margin: 0;
    }

    .card-sub {
      font-size: 0.76rem;
      color: var(--text-muted);
    }

    .bar-list {
      display: flex;
      flex-direction: column;
      gap: 14px;
    }

    .bar-item-head {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      gap: 10px;
      margin-bottom: 6px;
    }

    .bar-name {
      font-family: var(--mono);
      font-size: 0.82rem;
      color: var(--text-primary);
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    .bar-count {
      font-family: var(--mono);
      font-variant-numeric: tabular-nums;
      font-size: 0.8rem;
      color: var(--text-secondary);
      white-space: nowrap;
    }

    .bar-track {
      width: 100%;
      height: 8px;
      border-radius: 999px;
      background: rgba(255, 255, 255, 0.06);
      overflow: hidden;
    }

    .bar-fill {
      height: 100%;
      border-radius: 999px;
      background: linear-gradient(90deg, rgba(255, 255, 255, 0.55), #ffffff);
      transition: width 0.35s ease;
      min-width: 2px;
    }

    .bar-fill.alt {
      background: linear-gradient(90deg, rgba(52, 211, 153, 0.5), var(--green));
    }

    .trend-wrap {
      display: flex;
      align-items: flex-end;
      gap: 6px;
      height: 140px;
      padding-top: 12px;
    }

    .trend-col {
      flex: 1;
      height: 100%;
      display: flex;
      flex-direction: column;
      justify-content: flex-end;
      align-items: center;
      gap: 6px;
      min-width: 0;
    }

    .trend-count {
      font-family: var(--mono);
      font-size: 0.65rem;
      color: var(--text-muted);
      line-height: 1;
    }

    .trend-bar {
      width: 100%;
      max-width: 28px;
      border-radius: 6px 6px 3px 3px;
      background: rgba(255, 255, 255, 0.14);
      transition: height 0.35s ease, background 0.15s ease;
      min-height: 4px;
    }

    .trend-bar.has-data {
      background: linear-gradient(180deg, #ffffff 0%, rgba(255, 255, 255, 0.45) 100%);
    }

    .trend-day {
      font-family: var(--mono);
      font-size: 0.64rem;
      color: var(--text-muted);
      white-space: nowrap;
    }

    @media (max-width: 520px) {
      .trend-day {
        font-size: 0.56rem;
      }
      .trend-count {
        display: none;
      }
    }

    .table-scroll {
      width: 100%;
      overflow-x: auto;
      -webkit-overflow-scrolling: touch;
    }

    table {
      width: 100%;
      border-collapse: collapse;
      min-width: 440px;
    }

    th {
      text-align: left;
      font-size: 0.72rem;
      font-weight: 600;
      text-transform: uppercase;
      letter-spacing: 0.05em;
      color: var(--text-muted);
      padding: 0 10px 12px;
      border-bottom: 1px solid var(--border);
    }

    td {
      padding: 12px 10px;
      font-size: 0.84rem;
      border-bottom: 1px solid rgba(255, 255, 255, 0.04);
      color: var(--text-secondary);
      vertical-align: middle;
    }

    tr:last-child td {
      border-bottom: none;
    }

    .mono {
      font-family: var(--mono);
      font-variant-numeric: tabular-nums;
    }

    .version-pill {
      display: inline-block;
      padding: 3px 8px;
      border-radius: 6px;
      background: var(--surface-elevated);
      border: 1px solid var(--border);
      color: var(--text-primary);
      font-family: var(--mono);
      font-size: 0.76rem;
    }

    .empty-state {
      padding: 28px 12px;
      text-align: center;
      color: var(--text-muted);
      font-size: 0.86rem;
    }

    .spin {
      animation: spin 0.8s linear infinite;
    }

    @keyframes spin {
      from { transform: rotate(0deg); }
      to { transform: rotate(360deg); }
    }

    footer {
      margin-top: 22px;
      text-align: center;
      font-size: 0.76rem;
      color: var(--text-muted);
    }
  </style>
</head>
<body>
  <div class="shell">
    <main id="authView" class="auth-wrap">
      <section class="auth-card" aria-labelledby="loginTitle">
        <div class="brand-row">
          <div class="brand-mark" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 3v18"></path>
              <path d="M5 10l7-7 7 7"></path>
              <rect x="4" y="14" width="16" height="7" rx="2" opacity="0.45"></rect>
            </svg>
          </div>
          <div>
            <h1 id="loginTitle" class="brand-title">Install Analytics</h1>
            <p class="brand-subtitle">Cloudflare Workers + D1</p>
          </div>
        </div>
        <p class="auth-desc">Enter your admin password to view aggregated Android installation statistics.</p>
        <form id="loginForm" autocomplete="off">
          <label for="adminPassword" class="field-label">Admin Password</label>
          <div class="input-row">
            <input
              id="adminPassword"
              class="text-input"
              type="password"
              name="password"
              placeholder="Enter password"
              required
              autocomplete="current-password"
            />
            <button id="togglePwBtn" type="button" class="pw-toggle" aria-label="Show password">Show</button>
          </div>
          <button id="loginSubmitBtn" type="submit" class="btn-primary">Unlock Dashboard</button>
          <div id="loginError" class="alert-error hidden" role="alert"></div>
        </form>
        <div class="privacy-note">
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
            <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path>
          </svg>
          <span>Aggregated counts only. Zero personal data or install IDs shown.</span>
        </div>
      </section>
    </main>

    <main id="dashboardView" class="hidden" aria-live="polite">
      <header class="topbar">
        <div class="topbar-left">
          <div class="brand-mark" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <polyline points="22 12 18 12 15 21 9 3 6 12 2 12"></polyline>
            </svg>
          </div>
          <div>
            <h1 class="brand-title">Install Analytics</h1>
            <p class="brand-subtitle">Privacy-Friendly APK Counter</p>
          </div>
        </div>

        <div class="topbar-actions">
          <select id="autoRefreshSelect" class="select-pill" aria-label="Auto refresh interval">
            <option value="0">Auto: Off</option>
            <option value="30000" selected>Auto: 30s</option>
            <option value="60000">Auto: 60s</option>
          </select>
          <button id="refreshBtn" type="button" class="pill-btn">
            <svg id="refreshIcon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M21 12a9 9 0 1 1-2.64-6.36"></path>
              <polyline points="21 3 21 9 15 9"></polyline>
            </svg>
            <span>Refresh</span>
          </button>
          <button id="logoutBtn" type="button" class="pill-btn danger">Lock</button>
        </div>
      </header>

      <div class="status-strip">
        <div class="status-badge">
          <span class="status-dot" aria-hidden="true"></span>
          <span id="lastUpdatedLabel">Waiting for data…</span>
        </div>
        <div id="appFilters" class="app-filters" role="group" aria-label="Filter by app"></div>
      </div>

      <div id="dashError" class="alert-error hidden" role="alert" style="margin-top:0;margin-bottom:14px;"></div>

      <section class="kpi-grid" aria-label="Summary metrics">
        <article class="card card-hero">
          <p class="kpi-label">Total Unique Installations</p>
          <p id="kpiTotal" class="kpi-value">—</p>
          <p id="kpiTotalMeta" class="kpi-meta">Across all apps</p>
        </article>
        <article class="card">
          <p class="kpi-label">Last 24 Hours</p>
          <p id="kpiToday" class="kpi-value">—</p>
          <p class="kpi-meta">First launches</p>
        </article>
        <article class="card">
          <p class="kpi-label">Last 7 Days</p>
          <p id="kpi7d" class="kpi-value">—</p>
          <p class="kpi-meta">Rolling week</p>
        </article>
        <article class="card">
          <p class="kpi-label">Last 30 Days</p>
          <p id="kpi30d" class="kpi-value">—</p>
          <p class="kpi-meta">Rolling month</p>
        </article>
      </section>

      <section class="panels-grid">
        <article class="card">
          <div class="card-title-row">
            <h2 class="card-title">Installations by App</h2>
            <span id="appCountLabel" class="card-sub">0 apps</span>
          </div>
          <div id="appsList" class="bar-list">
            <div class="empty-state">No installations recorded yet.</div>
          </div>
        </article>

        <article class="card">
          <div class="card-title-row">
            <h2 class="card-title">Version Distribution</h2>
            <span id="versionCountLabel" class="card-sub">0 versions</span>
          </div>
          <div id="versionsList" class="bar-list">
            <div class="empty-state">No version data yet.</div>
          </div>
        </article>
      </section>

      <section class="card" style="margin-bottom:14px;">
        <div class="card-title-row">
          <h2 class="card-title">Daily Installations (Last 14 Days, UTC)</h2>
          <span class="card-sub">Aggregated counts</span>
        </div>
        <div id="trendChart" class="trend-wrap">
          <div class="empty-state" style="width:100%;">No daily trend data yet.</div>
        </div>
      </section>

      <section class="card">
        <div class="card-title-row">
          <h2 class="card-title">Recent Installation Activity</h2>
          <span class="card-sub">Latest 20 • Anonymized</span>
        </div>
        <div class="table-scroll">
          <table>
            <thead>
              <tr>
                <th>App ID</th>
                <th>Version</th>
                <th>Build</th>
                <th>Time (UTC)</th>
              </tr>
            </thead>
            <tbody id="recentBody">
              <tr>
                <td colspan="4" class="empty-state">No recent activity yet.</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <footer>
        Privacy-first counter • No personal data, device IDs, or IP addresses stored for analytics
      </footer>
    </main>
  </div>

  <script nonce="${nonce}">
    (function () {
      "use strict";

      var authToken = null;
      var selectedAppId = "";
      var refreshTimer = null;
      var isLoading = false;

      var authView = document.getElementById("authView");
      var dashboardView = document.getElementById("dashboardView");
      var loginForm = document.getElementById("loginForm");
      var adminPasswordInput = document.getElementById("adminPassword");
      var togglePwBtn = document.getElementById("togglePwBtn");
      var loginSubmitBtn = document.getElementById("loginSubmitBtn");
      var loginError = document.getElementById("loginError");

      var refreshBtn = document.getElementById("refreshBtn");
      var refreshIcon = document.getElementById("refreshIcon");
      var autoRefreshSelect = document.getElementById("autoRefreshSelect");
      var logoutBtn = document.getElementById("logoutBtn");
      var lastUpdatedLabel = document.getElementById("lastUpdatedLabel");
      var dashError = document.getElementById("dashError");
      var appFilters = document.getElementById("appFilters");

      var kpiTotal = document.getElementById("kpiTotal");
      var kpiTotalMeta = document.getElementById("kpiTotalMeta");
      var kpiToday = document.getElementById("kpiToday");
      var kpi7d = document.getElementById("kpi7d");
      var kpi30d = document.getElementById("kpi30d");

      var appCountLabel = document.getElementById("appCountLabel");
      var versionCountLabel = document.getElementById("versionCountLabel");
      var appsList = document.getElementById("appsList");
      var versionsList = document.getElementById("versionsList");
      var trendChart = document.getElementById("trendChart");
      var recentBody = document.getElementById("recentBody");

      function formatNum(n) {
        return Number(n || 0).toLocaleString();
      }

      function clearElement(el) {
        while (el.firstChild) {
          el.removeChild(el.firstChild);
        }
      }

      function showError(el, message) {
        el.textContent = message;
        el.classList.remove("hidden");
      }

      function hideError(el) {
        el.textContent = "";
        el.classList.add("hidden");
      }

      function formatRelativeTime(iso) {
        var dt = new Date(iso);
        if (isNaN(dt.getTime())) return iso || "—";
        var diffSec = Math.floor((Date.now() - dt.getTime()) / 1000);
        if (diffSec < 60) return "just now";
        if (diffSec < 3600) return Math.floor(diffSec / 60) + "m ago";
        if (diffSec < 86400) return Math.floor(diffSec / 3600) + "h ago";
        return Math.floor(diffSec / 86400) + "d ago";
      }

      function formatShortUtc(iso) {
        var dt = new Date(iso);
        if (isNaN(dt.getTime())) return iso || "—";
        return dt.toISOString().replace("T", " ").slice(0, 16) + " UTC";
      }

      function showAuthScreen(message) {
        authToken = null;
        stopAutoRefresh();
        dashboardView.classList.add("hidden");
        authView.classList.remove("hidden");
        if (message) {
          showError(loginError, message);
        } else {
          hideError(loginError);
        }
      }

      function showDashboardScreen() {
        authView.classList.add("hidden");
        dashboardView.classList.remove("hidden");
        startAutoRefresh();
      }

      function stopAutoRefresh() {
        if (refreshTimer !== null) {
          clearInterval(refreshTimer);
          refreshTimer = null;
        }
      }

      function startAutoRefresh() {
        stopAutoRefresh();
        var ms = Number(autoRefreshSelect.value || "0");
        if (!authToken || ms <= 0) return;
        refreshTimer = setInterval(function () {
          if (!document.hidden && authToken) {
            fetchStats();
          }
        }, ms);
      }

      function renderAppFilters(apps) {
        clearElement(appFilters);
        if (!Array.isArray(apps) || apps.length <= 1) return;

        var allBtn = document.createElement("button");
        allBtn.type = "button";
        allBtn.className = "filter-chip" + (selectedAppId === "" ? " active" : "");
        allBtn.textContent = "All apps";
        allBtn.addEventListener("click", function () {
          selectedAppId = "";
          fetchStats();
        });
        appFilters.appendChild(allBtn);

        apps.forEach(function (item) {
          var btn = document.createElement("button");
          btn.type = "button";
          btn.className = "filter-chip" + (selectedAppId === item.app_id ? " active" : "");
          btn.textContent = item.app_id;
          btn.addEventListener("click", function () {
            selectedAppId = item.app_id;
            fetchStats();
          });
          appFilters.appendChild(btn);
        });
      }

      function renderBars(container, items, totalCount, isAlt, emptyText) {
        clearElement(container);
        if (!Array.isArray(items) || items.length === 0) {
          var empty = document.createElement("div");
          empty.className = "empty-state";
          empty.textContent = emptyText;
          container.appendChild(empty);
          return;
        }

        items.forEach(function (item) {
          var row = document.createElement("div");

          var head = document.createElement("div");
          head.className = "bar-item-head";

          var name = document.createElement("span");
          name.className = "bar-name";
          name.textContent = item.label;
          name.title = item.label;

          var pct = totalCount > 0 ? Math.round((item.count / totalCount) * 1000) / 10 : 0;
          var count = document.createElement("span");
          count.className = "bar-count";
          count.textContent = formatNum(item.count) + " (" + pct + "%)";

          head.appendChild(name);
          head.appendChild(count);

          var track = document.createElement("div");
          track.className = "bar-track";

          var fill = document.createElement("div");
          fill.className = "bar-fill" + (isAlt ? " alt" : "");
          fill.style.width = Math.max(pct, item.count > 0 ? 2 : 0) + "%";

          track.appendChild(fill);
          row.appendChild(head);
          row.appendChild(track);
          container.appendChild(row);
        });
      }

      function renderTrend(trend) {
        clearElement(trendChart);
        if (!Array.isArray(trend) || trend.length === 0) {
          var empty = document.createElement("div");
          empty.className = "empty-state";
          empty.style.width = "100%";
          empty.textContent = "No daily trend data yet.";
          trendChart.appendChild(empty);
          return;
        }

        var maxVal = 1;
        trend.forEach(function (d) {
          if (d.count > maxVal) maxVal = d.count;
        });

        trend.forEach(function (d) {
          var col = document.createElement("div");
          col.className = "trend-col";
          col.title = d.day + ": " + d.count + " install" + (d.count === 1 ? "" : "s");

          var num = document.createElement("span");
          num.className = "trend-count";
          num.textContent = d.count > 0 ? String(d.count) : "";

          var bar = document.createElement("div");
          bar.className = "trend-bar" + (d.count > 0 ? " has-data" : "");
          var hPct = d.count > 0 ? Math.max(10, Math.round((d.count / maxVal) * 100)) : 4;
          bar.style.height = hPct + "%";

          var day = document.createElement("span");
          day.className = "trend-day";
          day.textContent = String(d.day || "").slice(5);

          col.appendChild(num);
          col.appendChild(bar);
          col.appendChild(day);
          trendChart.appendChild(col);
        });
      }

      function renderRecent(rows) {
        clearElement(recentBody);
        if (!Array.isArray(rows) || rows.length === 0) {
          var tr = document.createElement("tr");
          var td = document.createElement("td");
          td.colSpan = 4;
          td.className = "empty-state";
          td.textContent = "No recent activity yet.";
          tr.appendChild(td);
          recentBody.appendChild(tr);
          return;
        }

        rows.forEach(function (entry) {
          var tr = document.createElement("tr");

          var tdApp = document.createElement("td");
          tdApp.className = "mono";
          tdApp.style.color = "var(--text-primary)";
          tdApp.textContent = entry.app_id;

          var tdVer = document.createElement("td");
          var pill = document.createElement("span");
          pill.className = "version-pill";
          pill.textContent = "v" + entry.app_version;
          tdVer.appendChild(pill);

          var tdCode = document.createElement("td");
          tdCode.className = "mono";
          tdCode.textContent = entry.version_code ? String(entry.version_code) : "—";

          var tdTime = document.createElement("td");
          tdTime.className = "mono";
          tdTime.textContent = formatRelativeTime(entry.installed_at) + " • " + formatShortUtc(entry.installed_at);

          tr.appendChild(tdApp);
          tr.appendChild(tdVer);
          tr.appendChild(tdCode);
          tr.appendChild(tdTime);
          recentBody.appendChild(tr);
        });
      }

      function renderDashboard(data) {
        kpiTotal.textContent = formatNum(data.total_installations);
        kpiTotalMeta.textContent = selectedAppId ? "Filtered: " + selectedAppId : "Across " + formatNum((data.all_apps || data.apps || []).length) + " app(s)";
        kpiToday.textContent = formatNum(data.installations_today);
        kpi7d.textContent = formatNum(data.installations_7d);
        kpi30d.textContent = formatNum(data.installations_30d);

        var allApps = Array.isArray(data.all_apps) ? data.all_apps : (data.apps || []);
        renderAppFilters(allApps);

        var apps = Array.isArray(data.apps) ? data.apps : [];
        appCountLabel.textContent = apps.length + (apps.length === 1 ? " app" : " apps");
        renderBars(
          appsList,
          apps.map(function (a) { return { label: a.app_id, count: a.total }; }),
          data.total_installations,
          false,
          "No installations recorded yet."
        );

        var versions = Array.isArray(data.versions) ? data.versions : [];
        versionCountLabel.textContent = versions.length + (versions.length === 1 ? " version" : " versions");
        renderBars(
          versionsList,
          versions.map(function (v) {
            var label = selectedAppId ? "v" + v.app_version : v.app_id + " • v" + v.app_version;
            if (v.version_code) label += " (" + v.version_code + ")";
            return { label: label, count: v.count };
          }),
          data.total_installations,
          true,
          "No version data yet."
        );

        renderTrend(data.daily_trend || []);
        renderRecent(data.recent_activity || []);

        var now = new Date();
        lastUpdatedLabel.textContent = "Updated " + now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" });
      }

      async function fetchStats() {
        if (!authToken || isLoading) return;
        isLoading = true;
        refreshIcon.classList.add("spin");
        hideError(dashError);

        try {
          var url = "/api/stats";
          if (selectedAppId) {
            url += "?app_id=" + encodeURIComponent(selectedAppId);
          }

          var res = await fetch(url, {
            method: "GET",
            headers: {
              "Authorization": "Bearer " + authToken,
              "Accept": "application/json"
            },
            cache: "no-store"
          });

          if (res.status === 401) {
            showAuthScreen("Your session expired. Please sign in again.");
            return;
          }

          var payload = await res.json().catch(function () { return {}; });
          if (!res.ok) {
            showError(dashError, payload.error || "Unable to load statistics.");
            return;
          }

          renderDashboard(payload);
        } catch (err) {
          showError(dashError, "Network error while refreshing statistics.");
        } finally {
          isLoading = false;
          refreshIcon.classList.remove("spin");
        }
      }

      togglePwBtn.addEventListener("click", function () {
        var isHidden = adminPasswordInput.type === "password";
        adminPasswordInput.type = isHidden ? "text" : "password";
        togglePwBtn.textContent = isHidden ? "Hide" : "Show";
      });

      loginForm.addEventListener("submit", async function (event) {
        event.preventDefault();
        hideError(loginError);
        var password = adminPasswordInput.value;
        if (!password) return;

        loginSubmitBtn.disabled = true;
        loginSubmitBtn.textContent = "Verifying…";

        try {
          var res = await fetch("/api/auth/login", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ password: password }),
            cache: "no-store"
          });

          var payload = await res.json().catch(function () { return {}; });
          adminPasswordInput.value = "";

          if (!res.ok || !payload.token) {
            showError(loginError, payload.error || "Invalid admin password.");
            return;
          }

          authToken = payload.token;
          showDashboardScreen();
          await fetchStats();
        } catch (err) {
          showError(loginError, "Could not reach server. Check your connection.");
        } finally {
          loginSubmitBtn.disabled = false;
          loginSubmitBtn.textContent = "Unlock Dashboard";
        }
      });

      refreshBtn.addEventListener("click", function () {
        fetchStats();
      });

      autoRefreshSelect.addEventListener("change", function () {
        startAutoRefresh();
      });

      logoutBtn.addEventListener("click", async function () {
        var tokenToClear = authToken;
        showAuthScreen("");
        if (tokenToClear) {
          fetch("/api/auth/logout", {
            method: "POST",
            headers: { "Authorization": "Bearer " + tokenToClear },
            cache: "no-store"
          }).catch(function () {});
        }
      });

      document.addEventListener("visibilitychange", function () {
        if (!document.hidden && authToken && Number(autoRefreshSelect.value || "0") > 0) {
          fetchStats();
        }
      });
    })();
  </script>
</body>
</html>`;
}
