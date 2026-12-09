# No-Scroller

Android app for **intentional social media use**: the home screen has no feed, each network gets a hard daily budget, and links shared from WhatsApp open as a single post instead of dropping you into an infinite feed.

**Version:** 2.0.0 · **Package:** `com.noscroller.app` · **Min Android:** 8.0 (API 26) · **Target:** Android 16 (API 36)

**APK:** [GitHub Releases](https://github.com/Musul/no-scroller/releases/latest)  
**SHA-256:** `D7C3EBD8C39D1A94CFF820B3E970989C529CBA48B782711276E089DF088E0EB1`

> The APK is signed with the Android debug key so it is installable as a personal sideload. If you later install a build signed with a different key, uninstall the old one first.

---

## No-Scroller is anonymous. It cannot log in anywhere.

This is the single most important design decision in the app, and it was not a stylistic choice.

Versions up to 1.6.1 signed in to Instagram, Facebook, TikTok and X **inside the app's own WebView**, spoofed the User-Agent to look like Chrome, and replayed the account's session cookie from an OkHttp client to extract videos. Meta treats all three of those as the signature of a compromised account or a scraper, and it locked accounts for it — twice, in the case that prompted this rewrite. Meta also stopped supporting Facebook Login in Android WebViews in 2021 for the same reason.

So 2.0.0 removes the whole authenticated path:

- **No accounts, no login screen, no credential vault, no session cookies.**
- **No User-Agent spoofing.** The app sends the WebView's real User-Agent, and the HTTP client sends the same string.
- **No cookie replay.** The resolver never sends a cookie belonging to a user.
- **Login URLs are blocked** inside the app (`NoLoginPolicy`), so a login page can never load in the app's WebView.
- **First launch wipes everything older builds stored**: per-account WebView profiles, cookies, web storage, the credential vault and the saved account list.

If content needs a login, the app hands the link to **your own browser** through a Chrome Custom Tab. The session belongs to your browser; No-Scroller never sees a cookie, a password or a token.

---

## What changed in 2.0.0

- **Anonymous architecture.** Accounts, login, credential vault, cookie snapshots and per-account WebView profiles are gone.
- **New network hub.** Each network has a hub with the remaining budget, a browser-tab button, a paste-a-link box and that network's saved links.
- **Single-post viewer only.** The in-app feed browser was removed. Every link opens as one post: Instagram and Facebook through their public embed endpoints, TikTok and X through their public pages and public resolvers.
- **Budget now counts real time.** Wall-clock time in the viewer and in a browser tab opened from the app. The old scroll-activity timer is gone because there is no feed to scroll.
- **Hard limits are total.** When a network's budget is spent, nothing opens for that network: not the viewer, not a browser tab, not a link that arrives from WhatsApp. There is no extension button.
- **Browser tab enforcement.** While a tab is open, an exact alarm counts the time, a notification shows what is left, and when the budget runs out the app posts an alert and — if you grant the permission — covers the tab with a blocking overlay. Alarms are used instead of a service because Android stops a background service of an idle app after about a minute, which would silently stop the counter.
- **Rate limiting and caching.** The resolver makes one request per link, waits between requests to the same host, honours `Retry-After`, and caches results for ten minutes.

---

## Install

1. Download `NoScroller-2.0.0.apk` from [Releases](https://github.com/Musul/no-scroller/releases/latest).
2. Allow installing unknown apps for the file manager/browser you use.
3. Install it.

Or with ADB:

```powershell
adb install -r NoScroller-2.0.0.apk
```

### First setup

1. Open **No-Scroller**.
2. **Settings → Link handling → Open system settings** and enable **Open supported links** for Instagram, Facebook, TikTok and X.
3. Optional: **Settings → Notifications** to turn the remaining-time notification and the tab overlay on or off.

---

## How it works

### Home
- No feed on launch.
- Remaining time per network and in total.
- Saved-link inbox.
- Paste-a-link box.
- Setup card for Android link handling.

### Network hub
- Remaining budget for that network.
- **Open browser tab**: opens the network in a Chrome Custom Tab with your own browser session.
- **Read one post**: paste or pick a link, and it opens in the clean single-post viewer.
- When the budget is spent the hub shows the locked state and nothing opens.

### Single-post viewer
- One post, no feed, no recommendations.
- Instagram: `instagram.com/p/<code>/embed/captioned/`.
- Facebook: `plugins/video.php` / `plugins/post.php`.
- TikTok: the public page, with the `embed/v2` fallback.
- X: public `fxtwitter`/`vxtwitter` resolvers (toggleable), then the public page, then the official embed.
- Direct media (`.mp4`, `.m3u8`, `.webm`) plays in a minimal player.
- Photos, carousels and text posts render natively with the caption.
- Feed and profile navigation are blocked; login pages are blocked.
- Time spent reading counts against the network's budget.

### Browser tab
- Opens in your browser, so anything behind a login works with **your** session.
- No-Scroller counts the time while the tab is open.
- When the budget runs out you get a notification, and optionally a blocking overlay over the tab.

### Budget and hard limits
- Default **20 minutes per network per day** (configurable 5–120 min).
- The counter runs while you read a post in the app and while a tab you opened from the app is open.
- At zero, nothing opens for that network until midnight.

---

## Limits you should know

1. **No private content.** Private accounts, age-restricted posts and region-locked posts are not reachable from the anonymous viewer. Use the browser tab for those.
2. **No likes or comments from the app.** That needs a session, and a session is exactly what got accounts locked.
3. **No-Scroller cannot close a browser tab.** Android gives no app the ability to close another app's window. The overlay is the closest thing to it: it swallows touches and the back key, and only offers a way back into No-Scroller.
4. **Tab time is counted from launch until you come back to No-Scroller.** If you leave the tab and never return, the counter keeps running until the budget is spent. It never counts past the budget.
5. **The tab is not feed-blocked.** Inside your own browser the app has no control over navigation. That is the price of letting you use your own session.
6. **Public endpoints change.** Extractors are best-effort. Instagram and Facebook always fall back to the official embed, which is the surface designed for third parties.
7. **Automated access is still against some platforms' terms.** No-Scroller keeps the footprint small — one request per link, no crawling, rate limited, honest User-Agent — but it is still automated access to public pages.
8. **YouTube is not supported by design.**
9. **Sideloaded updates.** The release APK is debug-key signed. Automatic updates only work when the new APK is signed with the same key; the app verifies the certificate and shows a clear error otherwise.
10. **Tested on a Pixel 9a (Android 17, API 37).** The WebView test used the system WebView; the browser-tab test used Chrome Custom Tabs.

---

## Privacy

- No notification permission unless you enable the remaining-time notification.
- One exact alarm while a browser tab you opened is open; it is canceled when you come back. Nothing else runs in the background.
- No analytics, no account servers, no telemetry.
- Update checks contact GitHub Releases only.
- The optional public resolvers send the X link to `fxtwitter`/`vxtwitter`. Turn them off in Settings to parse the page locally instead.

---

## Build

Requirements: JDK 17, Android SDK 36, internet access for Gradle dependencies.

```powershell
.\gradlew.bat testDebugUnitTest assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

The release build is minified with R8 and signed with the local debug keystore. For real distribution, generate your own keystore and replace the release signing config.

### Tests

```powershell
.\gradlew.bat testDebugUnitTest
```

Covered: URL normalization, WhatsApp text extraction, network detection, post/profile/story classification, and the wall-clock budget counter (counting, stopping at the budget, blocking, persistence).

---

## Architecture

- **Kotlin 2.1 / Jetpack Compose / Material 3**
- **WebView** for the single-post viewer, with a URL policy that blocks feed navigation and every login URL
- **Chrome Custom Tabs** (`androidx.browser`) for anything that needs a session
- **AlarmManager** for the exact budget alarm and the countdown notification
- **Media3 ExoPlayer** for direct MP4/HLS playback
- **DataStore Preferences + kotlinx.serialization** for settings, links and usage
- **OkHttp + Jsoup** for public-page extraction
- **Coil** for post images

Key files:

```
app/src/main/java/com/noscroller/app/
  MainActivity.kt                  intents, tab session end
  MainViewModel.kt                 state, budget gating, entry points
  data/Models.kt                   networks, settings, usage
  data/AppRepository.kt            DataStore persistence
  data/SessionCleanup.kt           one-time wipe of pre-2.0 sessions
  usage/UsageTracker.kt            wall-clock budget counter
  links/LinkParser.kt              URL parsing / classification
  links/LinkResolver.kt            public extraction, rate limit, cache
  web/WebViewSupport.kt            WebView config, URL policies, login blocking
  web/ExternalLinks.kt             app-link hand-off (WhatsApp, Telegram, intent://)
  tabs/TabLauncher.kt              Chrome Custom Tab launch
  tabs/TabSession.kt               tab state, elapsed time and persistence
  tabs/TabAlarms.kt                exact limit alarm and countdown tick
  tabs/TabAlarmReceiver.kt         alarm entry point
  tabs/BlockOverlay.kt             blocking overlay over the tab
  updates/UpdateManager.kt         GitHub Releases check, download and install
  ui/                              Compose screens
```

---

## Final notes

- The timer measures time on a network, not app usage: settings and the saved-link inbox are free.
- The viewer is deliberately feed-less: no next video, no recommendations, no infinite scroll.
- If a network changes its page and a video stops extracting, the fallback keeps you on one post.
