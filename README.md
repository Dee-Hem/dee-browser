# Dee Browser

A complete Android web browser built with Kotlin and Jetpack Compose, using the system
WebView as its engine. Split-screen browsing is the signature feature: two fully
independent panes, each with its own tabs, address bar, zoom and desktop-site setting.

The APK is built entirely by GitHub Actions. You do not need a laptop, Android Studio or
a local Android SDK.

---

## What it does

**Browsing**

- Full omnibox: type a URL, a search term, or pick a suggestion from history, bookmarks
  and the search engine (Google, DuckDuckGo, Bing, Ecosia, Startpage or a custom URL).
- Chrome-like mobile user agent built from the installed WebView version, with a
  per-tab "Request desktop site" toggle.
- Back / forward with long-press history, pull-to-refresh, hardware back, text zoom,
  scroll position restore, keep-screen-on during video, picture-in-picture where the
  device supports it.
- Custom error page with a retry button, insecure-connection warning with
  "Go back / Proceed anyway", HTTP authentication dialog, JavaScript alert / confirm /
  prompt dialogs, file upload chooser, camera and microphone permission prompts,
  geolocation prompt, downloads, Safe Browsing warnings and renderer-crash recovery.
- External links (`intent:`, `mailto:`, `tel:`, `market:`, …) open in their app, with
  `browser_fallback_url` and "Search instead" fallbacks.
- Google sign-in detection: pages that refuse embedded browsers offer a Custom Tab
  "secure window" instead.

**Tabs**

- Unlimited tabs, portrait/landscape, tab strip on tablets and in landscape.
- Grid switcher with page previews, swipe-to-close, long-press menu (close, close
  others, duplicate, pin, move to the other pane), search tabs, close all with undo.
- Tab groups with a name and colour, pinned tabs, a recently-closed stack.
- Background tabs are paused; sessions and back/forward stacks are written to disk and
  restored after a restart (private tabs are never saved).

**Split screen**

- Vertical split in landscape, top/bottom in portrait.
- Two independent panes, each with its own tab list, address bar, zoom and desktop mode.
- Draggable divider (25%–75%, snaps to 25/50/75, double-tap resets), active-pane
  highlight, swap panes, close pane, move tab between panes, open a link in the other
  pane, optional synced scrolling, single-pane audio unless "play audio from both" is on.
- Full-screen video works inside either pane.

**Privacy and security**

- Private tabs use a separate WebView profile when the device supports multi-profile,
  otherwise cookies and cache are wiped on close. No history, no previews.
- Optional FLAG_SECURE while a private tab is visible.
- Ad/tracker blocking through `shouldInterceptRequest` with a bundled host blocklist,
  cosmetic CSS, first-party and essential whitelists, per-site override and a counter.
- Per-site settings (blocking, JavaScript, dark mode) with revoke.
- HTTPS-only mode, Do Not Track / Global Privacy Control headers, third-party cookie
  blocking, Safe Browsing, file and content access disabled, token-checked JS bridge.

**Reading and tools**

- Reader mode with a bundled readability extractor, font size and light/sepia/dark themes.
- Find in page with match counter, read aloud via Android text-to-speech.
- Dark mode for the app and algorithmic dark mode for pages where WebView supports it.
- Downloads through DownloadManager with progress, pause/resume, retry, cancel and open;
  `blob:` and `data:` downloads are saved through the JS bridge.
- Room-backed history grouped by day with search and delete, bookmarks with folders,
  search, import/export, pinning and a bookmarks view, print and save-as-PDF through
  `createPrintDocumentAdapter`, share, copy, QR codes and add-to-home-screen shortcuts.
- Settings screen, About screen, site-permission list, clear-browsing-data by range.

---

## Project layout

```
app/src/main/java/com/deehem/browser/
  DeeApp.kt              Application, database and settings singletons
  MainActivity.kt        Single activity, ActivityHost implementation, Compose host
  model/                 Tab, pane, dialog and reader models
  data/                  Room entities/DAOs/database and session persistence
  core/                  URL helpers, settings, blocklist, permissions, JS bridge,
                         WebView engine, download manager wrapper
  ui/                    ViewModel, browser root, toolbar, panes, switcher,
                         dialogs, overlays, screens and theme
app/src/main/assets/     blocklist.txt and readability.js
.github/workflows/       build.yml (debug fallback, signed release, APK artifact)
```

The app is edge-to-edge and Material 3, with a single module and `minSdk 26`,
`targetSdk 34`, `compileSdk 34`.

---

## Build it with GitHub Actions

1. Push this project to a GitHub repository on the `main` branch. The workflow runs on
   every push to `main` and can also be started by hand from the Actions tab
   (**Build Dee Browser → Run workflow**).
2. The workflow installs JDK 17, accepts the SDK licences, installs
   `platforms;android-34` and `build-tools;34.0.0` if they are missing, sets up
   Gradle 8.7 and builds the APK. There is intentionally no Gradle wrapper JAR and no
   `local.properties`: nothing needs to be generated on your machine.
3. When the build finishes, open the run:
   - **Artifacts → DeeBrowser-apk** contains the APK.
   - On `main` (and manual runs) a release is published as
     **Dee Browser v1.0.&lt;run number&gt;** with the APK attached as
     `DeeBrowser-v1.0.&lt;run number&gt;.apk`.

### Signed releases (optional, four secrets)

If the four signing secrets are present the workflow builds a signed **release** APK
(minified with R8); otherwise it builds a debug APK so the workflow still succeeds.

You can create the keystore on the phone itself, for example in Termux:

```bash
pkg install openjdk-17
keytool -genkeypair -v -keystore dee.jks -alias dee \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass YOUR_STORE_PASSWORD -keypass YOUR_KEY_PASSWORD \
  -dname "CN=Dee Browser, OU=Personal, O=Dee, L=City, S=State, C=US"
base64 -w0 dee.jks > dee.b64
```

`dee.b64` is one long line. On github.com (desktop mode in the phone browser) open
**Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the whole contents of `dee.b64` |
| `KEYSTORE_PASSWORD` | your store password |
| `KEY_ALIAS` | `dee` |
| `KEY_PASSWORD` | your key password |

Re-run the workflow. The APK becomes a properly signed release you can install over
older versions.

### Install the APK

Download the APK from the release or the workflow artifact, open it on the phone and
allow installs from that app when Android asks. Dee Browser asks for internet, camera,
microphone, location, notifications (Android 13+) and, on older Android, storage
permission for downloads. Location, camera and microphone are only used when a site
requests them and you tap Allow.

To make it the default browser, open **Settings → Default browser** inside the app, or
use Android's **Settings → Apps → Default apps**.

---

## Limitations (honest list)

- The rendering engine is the system WebView. Anything WebView cannot do, the browser
  cannot do. Multi-profile private browsing needs a recent WebView; on older versions
  the app falls back to clearing cookies and cache when the private tab closes.
- Do Not Track / GPC headers are added to top-level page loads from the address bar.
  WebView gives no API to add headers to every subresource request.
- Muting a tab mutes HTML media elements through injected JavaScript; Web Audio API
  output is not covered. Single-pane audio relies on pausing the other pane's media.
- DownloadManager has no real pause: "Pause" cancels and "Resume" starts the download
  again from the beginning.
- Save as PDF goes through Android's print dialog (choose "Save as PDF"); there is no
  headless PDF writer.
- Reader mode uses a compact bundled extractor, not Mozilla's full Readability.js, with
  a plain-text fallback when extraction fails.
- Picture-in-picture is the app window; per-video PiP depends on the site.
- Page previews are captured from tabs attached to the screen, so background tabs can
  show a letter placeholder until they are opened once.
- Search suggestions require a network connection and can be turned off in Settings.

## Privacy

No accounts, no analytics, no remote sync. History, bookmarks, downloads and settings
stay in the app's private storage. Private tabs never reach the database and their
cookies are removed when they close.
