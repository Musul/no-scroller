# No-Scroller

Android app for **intentional social media use**: the home screen has no feed, each network gets a hard daily budget, and links shared from WhatsApp open as a single post or raw video instead of dropping you into an infinite feed.

**APK:** [GitHub Releases](https://github.com/Musul/no-scroller/releases/latest)  
**Package:** `com.noscroller.app`  
**Version:** 1.6.1  
**Min Android:** 8.0 (API 26)  
**Target:** Android 16 (API 36)  
**SHA-256:** `16427DBFDE0526D8B528A62E6EE9E2634D4EC4C8B15877D25C8B1102F1C4D9B3`

> The APK is signed with the Android debug key so it is installable as a personal sideload. If you later install a build signed with a different key, uninstall the old one first.

---

## Install

1. Download `NoScroller-1.6.1.apk` from [Releases](https://github.com/Musul/no-scroller/releases/latest).
2. Allow installing unknown apps for the file manager/browser you use.
3. Install it.

Or with ADB:

```powershell
adb install -r NoScroller-1.6.1.apk
```

### What changed in 1.6.1

- **Shared links open in the timed browser.** Links received from WhatsApp, the browser or the share sheet now go straight to that network’s timed browser instead of the clean single-post viewer. The real site renders comments, carousels, login walls and everything else; the daily timer still applies.
- **The clean viewer is now in-app only.** Links pasted or opened from the saved-links inbox still use the clean single-post view. The external link flow no longer depends on embeds or extractors.
- **Fullscreen buttons fixed.** The ⛶ buttons in the timed browser now scroll away with their video instead of sticking to the top, and buttons for recycled/removed videos are cleaned up so they no longer overlap.
- **Trade-off:** shared links now count against the daily budget and can show the feed. Non-social links still open in the system browser. Hard limits still apply.

### What changed in 1.6.0

- **Material 3 Expressive redesign.** New bold typography, very rounded shapes, springy press animations, staggered cards, animated clocks and progress, and a custom navigation transition. The Home, Settings, Accounts, Inbox, Login, timed browser and single-post viewer were rebuilt around the same design system.
- **AMOLED dark by default.** The app now uses a pure-black background and near-black surfaces by default, so OLED pixels stay off and the app uses less battery. Settings → Appearance switches between **AMOLED, Dark, Light and System**.
- **Theme-aware system bars.** Status/navigation bar icons and content colors follow the selected theme; text outside cards is no longer black on black.
- **Expressive single-post reader.** Larger rounded media card, caption card, pill buttons and a solid, status-bar-aware viewer bar.
- **Animated navigation and lists.** Spring-based screen transitions, animated progress rings, theme previews and card press feedback.
- All 1.5.1 fixes are included.

### What changed in 1.5.1

- **The single-post top bar is readable again.** It now has a solid background and an explicit content color, so the back arrow, title and three-dot menu no longer disappear into a transparent/black bar.
- **The top bar clears the Android status bar.** In post mode and in immersive media mode the controls respect the status-bar area, so they no longer sit under the notification header.
- System status and navigation bar icons are restored with the correct light/dark appearance after leaving full screen.
- This release also repairs the cases where the bar appeared black on a black post/video.

### What changed in 1.5.0

- **Image posts and carousels are readable again.** A shared image post or carousel no longer forces one image into a black full-screen view. The post opens in a scrollable reader where you can swipe through the carousel, read the caption and tap **View comments**.
- **Comments are one tap away.** The clean single-post page starts in reader mode for image posts. If the network account is signed in, it loads the real post page so comments are visible; otherwise it keeps the lighter embed. Video posts still open in the full-screen player.
- **App links open their app.** `whatsapp://`, `wa.me`, `api.whatsapp.com`, `chat.whatsapp.com`, `tg://`, `t.me`, `mailto:`, `tel:`, `sms:`, `market:` and `intent://` links are handed to Android instead of being blocked or landing on WhatsApp’s download page. This fixes Linktree-style “Chat on WhatsApp” buttons.
- **Automatic updates from GitHub Releases.** On launch the app checks `Musul/no-scroller` for a newer release, downloads the APK, verifies its SHA-256 and signing certificate, and opens the Android installer. Android always asks for the final confirmation; a normal sideloaded app cannot install silently. Settings → Updates has an on/off switch and **Check now**.
- Reader mode keeps the single-post navigation block: feed and profile links are still blocked.

### What changed in 1.4.1

- **Post mode now starts with “Fit video”**. Portrait reels and videos are shown complete with black bars instead of being cropped to fill the screen. “Fill video” remains available in the three-dot menu.
- **Stalled videos fall back automatically.** If a post video only paints its first frame, never starts playing, or reports a playback error, the app opens the original post in the timed browser after a short check, instead of leaving a frozen thumbnail.
- **Black carousels fall back automatically.** If the clean post page ends up with no playing video and no visible full-screen image (for example, an Instagram carousel the embed cannot render), the app now redirects to the timed browser.
- The same media check is used for native videos, clean-post WebViews and failed link resolution.

### What changed in 1.4.0

- **Automatic timed-browser fallback.** If the single-post viewer cannot resolve or play a video, or the clean post page fails to load, the app now opens the original post in the timed browser instead of leaving you on an error screen. A snackbar explains the fallback.
- **Full-screen button on videos in the timed browser.** A small ⛶ button appears at the top-right of every `<video>` in the timed browser. Tapping it opens the page video in a true full-screen dialog with a close button, using WebView’s custom-view support.
- The full-screen custom view hides the status and navigation bars and restores them when closed.
- WebView pop-ups and custom views are dismissed when leaving the browser, so no stray dialogs remain.

### What changed in 1.3.0

- **Full-screen media when you open a shared link.** Instagram reels/posts, Facebook videos, TikTok videos and X posts now open with the media filling the screen instead of a page with headers, captions and comments. The single-post feed block is unchanged.
- **The fallback embed view hides the site chrome** (profile header, “View on Instagram”, comments/action bar) and turns the video or largest image into a fixed full-viewport player. Portrait videos fill the screen; landscape videos keep their full frame with black bars.
- **“Fill video / Fit video” toggle** in the full-screen menu, so you can choose between TikTok-style fill and seeing the entire frame.
- **Native videos are full-screen too**, with a floating back/menu overlay and immersive mode (status and navigation bars hidden). Portrait videos use `RESIZE_MODE_ZOOM`; landscape videos use `FIT`.
- **Image posts open in a full-screen swipeable pager**, with “Post details” in the menu for the caption and actions.
- **The single-post page can be exited** to the normal layout with “Exit full screen” and re-entered from the “Full screen” action.

### What changed in 1.2.0

- **Instagram login diagnostics and recovery.** When Instagram rejects a sign-in and returns `/?e=...` (for example `1348020`) or a security checkpoint, the login screen now explains that the rejection comes from Instagram, not from No-Scroller, and offers **Open in browser**, **Clear session & retry** and **Retry**.
- **Accounts now have a “Clear session” action** in the account menu, separate from deleting the account. It removes the profile cookies and web storage, then lets you sign in again.
- **You can update the saved login** for an existing account from the account menu, without deleting and re-adding the account. Useful when the password changed.
- **The WebView now identifies as regular mobile Chrome**, not “Android WebView”, in both the User-Agent string and the `navigator.userAgentData` client hints. Meta properties can see the old `Android WebView` brand in client hints even when the legacy User-Agent was already cleaned.
- **Third-party cookies are configured through the account’s WebView profile**, not the process-wide default cookie manager. This is the correct instance when AndroidX WebKit multi-profile is active.
- The desktop UA now uses the WebView’s real Chrome major version instead of a hard-coded Chrome 131 string.

> **Important:** Instagram can reject a login server-side with error `1348020` even in a normal Chrome/Edge session. When that happens, no WebView setting can complete the login. Wait a few hours, switch networks, or finish Instagram’s security check in a real browser; the app now tells you when this is the case instead of looping silently.

### What changed in 1.1.0

- **Fixed the blank X/TikTok login screens.** The WebView inside Compose was using `WRAP_CONTENT`; in that state, modern CSS `100dvh` units resolve to `0px`, collapsing X's new Jetfuel login page and similar layouts. All WebViews now use `MATCH_PARENT`, so `dvh/svh` get the real viewport.
- The app now sends accounts that are not connected to the **login screen** instead of opening a browser session and consuming timer time.
- TikTok's “Get the full app experience” sheet is dismissed automatically by the login helper (“Not now”).
- Facebook single-post links were verified opening in the clean single-post view with the video visible.
- Tested on an **Android 17 (API 37) emulator with WebView 145**. The latest Android System WebView at the time of writing is **159.x** (November 2026); the app uses the system WebView.

---

## First setup

1. Open **No-Scroller**.
2. **Settings → Link handling → Open system settings**.
3. On Android 12+, enable **Open supported links / Add links** for:
   - Instagram
   - Facebook
   - TikTok
   - X
4. Add an account per network from the home cards.
5. Sign in. When the session is ready, tap **Save session**.
6. Optional: set the daily limit, idle timeout, PIN and app lock.
7. Optional: choose **Español** or **English** in Settings → Language.

### Link handling caveat

WhatsApp sometimes opens links in its own in-app browser, which no third-party app can intercept. The reliable fallback is:

**WhatsApp → Share → No-Scroller**

That works even when Android does not let No-Scroller be the default link handler.

YouTube links are intentionally not handled; they open in YouTube as requested.

---

## What is implemented

### Home / focus hub
- No feed on launch.
- Remaining time per network and total.
- Account count per network.
- Saved-link inbox.
- Paste-a-link box.
- Setup card for Android link handling.
- Reminder to use WhatsApp Share.

### Accounts
- Multiple accounts per network.
- Default account per network.
- Account labels.
- Re-login.
- Delete account + session.
- Optional encrypted username/password vault (Android Keystore, AES-GCM). “Fill saved login” only fills fields; it never submits a form and never sends credentials anywhere.
- Session isolation through modern WebView multi-profile support. On old WebViews the app shows a warning and uses best-effort cookie snapshots.

### Hard timer
- Default **20 minutes per network per day** (configurable 5–120 min).
- Starts when you touch/scroll in a network’s feed, or while a video is playing.
- Pauses after 10 seconds without scroll/tap/video (configurable 10/20/30/60 s).
- Stops when the app leaves the foreground; there is no background service.
- Timer chip in the top-right corner while browsing.
- **Hard stop at zero**: the feed is replaced by a lock screen until midnight. There is no “extend” button.
- Viewing a single shared link is exempt from the feed timer; the clean link viewer has no feed.
- Usage persists across app restarts.
- Resets automatically with the date.

### Link viewer
- **TikTok**: on-device extraction of the direct MP4, with page cookies and referer headers. Tested playing a real TikTok video.
- **X**: public fxtwitter/vxtwitter resolvers (toggleable for privacy), local page parsing fallback, direct video, photos, text posts and official single-post embed fallback. Tested with a real X video and a text post.
- **Instagram / Facebook**: on-device extraction where the page allows it; otherwise a single-post embed/clean WebView. No feed and no recommended content. Tested with a public Facebook video link: it opened in the clean single-post view with the video visible.
- **Direct media**: `.mp4`, `.m3u8`, `.webm` links play in a minimal player.
- Photos and text posts are rendered natively with the caption, carousel paging, **View comments** and copy-link actions. The clean single-post page starts in a scrollable reader for image posts, so the caption and comments stay reachable.
- “Open post” opens only the single post in a constrained WebView. Feed/profile navigation is blocked; likes/comments still work where the site allows them.
- Stories, profiles and feed links are not treated as single posts: the app offers to open them in the timed browser instead.
- Links are saved automatically to the inbox.
- Error states offer retry, clean view, copy link, and open in timed browser.

### Updates
- Checks the latest GitHub Release on launch (no background service).
- Downloads the APK, verifies SHA-256 and the signing certificate before installing.
- Opens the Android package installer; the final confirmation is required by Android.
- Settings → Updates: automatic updates on/off, current status and **Check now**.

### No notification / no background
- No notification permission.
- No services, alarms, WorkManager jobs or background timers.
- Closing the app stops the timer and pauses the WebView.
- No telemetry, analytics or account servers.

### Language
- English and Spanish.
- System default or forced language.
- Settings and all app UI are localized.

### PIN
- Optional 4-digit PIN.
- Optional app lock on launch.
- Settings requires the PIN.
- Removing the PIN is possible from Settings.
- If you forget the PIN, Android’s “Clear storage” is the recovery path; this deletes accounts and saved links.

---

## Platform limits you should know

1. **Facebook and Instagram may still block embedded logins on some accounts/versions.** The blank X/TikTok screen bug is fixed in 1.1.0, but Meta can present a login wall, an app redirect or an auth-platform error.  
   - If Instagram returns `/?e=1348020` (or another `e=` code) after the CAPTCHA, the rejection is server-side. It can happen in normal Chrome/Edge too; the app detects it and shows a banner with recovery actions.
   - Try **Desktop mode** in the login screen first.
   - Make sure Android System WebView is updated.
   - If the same account also fails in Chrome, wait a few hours, switch networks, or complete Instagram’s security check in the real browser before retrying. A WebView setting cannot bypass a server-side account block.
2. **Extractors are best-effort.** TikTok’s page format can change; X relies partly on public resolvers; Instagram/Facebook may need a session. The app always falls back to a single-post clean view instead of the feed.
3. **Multi-account isolation** needs AndroidX WebKit multi-profile support (modern WebView). Without it, the app warns you and uses cookie snapshots, which can make sessions interfere.
4. **The release APK is debug-key signed**, suitable for personal sideloading. It is not a Play Store release. Automatic updates only work when the new APK is signed with the same key as the installed app; the app verifies the certificate and shows a clear error otherwise.
5. **Tested on a physical Pixel 9a (Android 17, WebView 158.x)** and on emulators (Android 17/API 37 and Android 13 for old-WebView behavior). The current Android System WebView release is **159.x** (November 2026); the app uses the system WebView, not a bundled one.
6. **Platform terms of service** may prohibit automated extraction or embedding. This is a personal-use tool; you are responsible for how you use it.
7. **YouTube is not supported by design.**
8. **The final update confirmation is an Android requirement.** The app can detect, download and open the installer automatically, but a normal sideloaded app cannot install an APK silently.

---

## Why Kotlin instead of Rust

Rust cannot render an Android UI or drive the system WebView. The Android shell, WebView lifecycle, cookies/profiles, intents, Compose UI and Media3 player are all Kotlin/Java APIs. Rewriting a networking/parser layer in Rust would add JNI, NDK and packaging complexity while the real performance bottleneck remains the WebView renderer and network. The app therefore uses **Kotlin + Jetpack Compose**, which is the fast and correct choice here.

## Why not CloakDroid / GeckoView

The blank X/TikTok screens were **not** an anti-bot limitation in this case. They were caused by the WebView being laid out as `WRAP_CONTENT` inside Compose, which makes CSS `100dvh` resolve to `0px` and collapses the login page. Setting `MATCH_PARENT` fixed the page without replacing the browser engine.

GeckoView is a valid alternative, but it is heavy:

- The arm64 GeckoView AAR is around **90 MB compressed** and roughly **190 MB uncompressed**; installed footprint is larger.
- It increases startup time and memory use compared with the system WebView.
- CloakDroid is a full GeckoView browser with anti-detect/proxy features, not a small library. On a Pixel 6 it can run smoothly, but it is noticeably heavier than WebView and unnecessary for this app now.
- GeckoView has no simple public cookie API; raw-video extraction would need a WebExtension or a different extraction path.

If X/TikTok ever become truly incompatible with WebView again, a separate optional GeckoView build is the next step, not a replacement of the current lightweight APK.

---

## Build

Requirements:
- JDK 17
- Android SDK 36 (`platforms;android-36`, build-tools 35/36)
- Internet access for Gradle dependencies

```powershell
.\gradlew.bat testDebugUnitTest assembleRelease
```

Output:

```
app/build/outputs/apk/release/app-release.apk
```

The release build is minified with R8 and signed with the local debug keystore (see `app/build.gradle.kts`). For a real distribution, generate your own keystore and replace the release signing config.

### Tests

```powershell
.\gradlew.bat testDebugUnitTest
```

Covered:
- URL normalization, WhatsApp text extraction, network detection, post/profile/story classification.
- Timer start, idle pause, budget stop, persistence and initial blocked state.

---

## Architecture

- **Kotlin 2.1 / Jetpack Compose / Material 3**
- **WebView** with AndroidX WebKit profiles for per-account cookie/storage isolation.
- **Media3 ExoPlayer** for direct MP4/HLS playback.
- **DataStore Preferences + kotlinx.serialization** for settings, accounts, links and usage.
- **OkHttp + Jsoup** for link extraction.
- **Coil** for post images.
- **Android Keystore** for optional encrypted credentials.
- **No services, receivers, alarms or notifications.**

Key files:

```
app/src/main/java/com/noscroller/app/
  MainActivity.kt                  deep links / share intents
  MainViewModel.kt                 app state and account/link actions
  data/Models.kt                   networks, accounts, settings, usage
  data/AppRepository.kt            DataStore persistence
  data/CredentialVault.kt          Keystore-encrypted credentials
  data/PinHasher.kt                PBKDF2 PIN hashing
  usage/UsageTracker.kt            the scroll-only hard timer
  web/SessionManager.kt            WebView profiles / cookies
  web/WebViewSupport.kt            WebView config, popups, clean mode
  links/LinkParser.kt              URL parsing / classification
  links/LinkResolver.kt            TikTok/X/IG/FB/direct media extraction
  web/ExternalLinks.kt             app-link hand-off (WhatsApp, Telegram, intent://)
  updates/UpdateManager.kt         GitHub Releases check, download and install
  ui/                              Compose screens
```

---

## Final notes

- The timer measures **feed engagement**, not app usage: login, settings and single-link viewing are not counted.
- The link viewer is deliberately separated from the feed. It has no “next video”, no recommendations and no infinite scroll.
- If a network changes its page and a video stops extracting, the fallback still keeps you on one post; the feed is not an option.
