# Privacy Policy

**Last Updated:** December 26, 2026

Aperture (`com.aperture.app`) is an open-source (**GPL-3.0**) Android and Android TV media player and library hub developed at [github.com/Clash-Projects/aperture](https://github.com/Clash-Projects/aperture).

> **Trakt Notice:** Aperture uses Trakt but is not endorsed or certified by Trakt.

---

## 1. Overview

- **No account required:** You can use Aperture's player, readers, library, downloads, and addon browser without signing in to any service.
- **No ads, telemetry, or analytics:** Aperture does not embed advertising SDKs, behavioral tracking, analytics beacons, or crash-reporting trackers.
- **No data selling or redistribution:** Aperture does not sell user data or redistribute third-party tracker catalogs or datasets.

---

## 2. Local-First Data

By default, all of your data stays strictly on your device using Android **Room** and **DataStore**:

- Watchlist (Watch Later), Favorites (Liked), Watch History, Reading History, and Continue Watching progress
- Offline downloads (saved to `Downloads/Aperture/<Title>/`)
- App preferences, theme/layout settings, and playback defaults
- Installed addon configurations and per-title stream preferences
- Optional rotating diagnostic logs stored locally in `Settings → Diagnostics` (never uploaded automatically; you can clear them anytime)

---

## 3. Optional Google Sign-In & Cloud Sync

If you choose to sign in with Google (via Android **Credential Manager**):

- Aperture syncs up to **6 watch profiles** (including optional Kids Profiles) and your library/watch progress data to **Firebase Firestore** under **owner-only security rules** (only the authenticated account owner can read or write its data).
- Profile avatars picked from your device are handled locally through Android's Photo Picker.
- **Deletion:** You can delete individual profiles or delete your Google/Aperture cloud account and its associated Firestore data directly from inside **Settings → Accounts & sync**.

---

## 4. Optional Third-Party Trackers (Trakt, SIMKL, MDBList)

Connecting any tracker is completely optional and controlled by you under **Settings → Accounts & sync**. All three integrations communicate directly between your device and the tracker's official HTTPS API — Aperture does not operate a proxy server that stores your tracker credentials.

### Trakt.tv
- **Authentication:** Uses **OAuth 2.0 PKCE** (`https://ayush9942.github.io/aperture-auth/trakt/callback.html` bouncing into `aperture://trakt/callback`) with **no embedded client secret**.
- **Data accessed & synced:** When connected, Aperture displays your Trakt profile (`username`), loads your personal lists/history (Watch History, Currently Watching, Watch Later/Watchlist, Favorites/Liked, Collection, Rated, Recommendations, and Custom Lists), and syncs your watch history, watchlist, and favorites when you use those features or tap **Sync Now** / **Sync everything to all apps**.
- **Caching & fair use:** Responses and artwork are cached locally (home feed cached in memory; images cached by Coil) to minimize repeated requests, and HTTP `429 Retry-After` rate-limit headers are respected.
- **Attribution:** *Aperture uses Trakt but is not endorsed or certified by Trakt.*

### SIMKL
- **Authentication:** Uses **OAuth 2.0 PKCE** (`aperture://simkl/callback`) on Mobile and **Device PIN Code** login on Android TV, with no embedded client secret.
- **Data accessed & synced:** Displays your SIMKL username, loads your personal lists (Watching, Plan to Watch, Recently Watched, On Hold, Dropped) and trending/best discovery rows, and syncs watchlist, watching/completed states, and watch history when enabled.

### MDBList
- **Authentication:** Uses **OAuth 2.0 PKCE** (`https://ayush9942.github.io/aperture-auth/mdblist/callback.html` bouncing into `aperture://mdblist/callback`), **TV Device Code** login, or an optional user-provided **API key**, with no embedded client secret.
- **Data accessed & synced:** Displays your MDBList username, loads your Watchlist, Watch History, Collection, Rated items, User/Liked/Top Lists, and syncs watchlist, collection, and watch history when enabled.

### Token Storage & Disconnection
- Access tokens, refresh tokens, and API keys for Trakt, SIMKL, and MDBList are stored **locally on your device in DataStore**.
- You can disconnect any tracker anytime under **Settings → Accounts & sync**, which immediately clears its locally stored tokens and stops further API calls. You can also revoke Aperture's access at any time from your account settings on Trakt, SIMKL, or MDBList.

---

## 5. External Addons & Metadata

- Aperture ships with **no bundled media, streams, or third-party addon manifests**.
- Media streams, catalogs, and chapter sources come strictly from **addons you choose to install and enable**.
- When browsing built-in anime/manga discovery, requests go to the public **AniList** GraphQL API.
- Requests made by Aperture include a built-in **tracker and ad host blocker** to filter known tracking and advertising domains from addon requests and embedded streams.
- Because external addons are operated by third parties outside Aperture's control, their own privacy practices apply when you connect and request content from them.

---

## 6. Permissions & Media Access

- **Internet / Network:** Needed to reach user-installed addons, optional AniList metadata, and any optional sync services you connect.
- **Zero-Permission Photo Picker:** Used for selecting custom profile avatars without requesting broad gallery or media permissions.
- **Storage Access Framework (SAF):** Used for exporting/importing JSON backups and importing addon files without requiring broad storage permissions.

---

## 7. Data Retention & Deletion

You remain in full control of your data:

- **Disconnect a tracker:** Open **Settings → Accounts & sync**, tap the connected service (Trakt, SIMKL, or MDBList), and tap **Disconnect**. This clears its local tokens and stops syncing immediately.
- **Clear local history / logs:** Clear watch history from **Library**, and clear diagnostic logs from **Settings → Diagnostics**.
- **Delete cloud account:** Open **Settings → Accounts & sync** and use the account deletion option to permanently delete your Aperture cloud profile and Firestore data.
- **Delete all local data:** Clear Aperture's app storage in Android system settings or uninstall the app. This permanently removes all Room databases, DataStore preferences, cached artwork, and tokens from your device. (Files you manually saved in public `Downloads/Aperture/` can be deleted with your file manager.)

---

## 8. Contact

If you have privacy questions, data concerns, or want to report an issue:

- **GitHub Issues:** [https://github.com/Clash-Projects/aperture/issues](https://github.com/Clash-Projects/aperture/issues)
- **Telegram:** [https://t.me/ayush9942](https://t.me/ayush9942)
