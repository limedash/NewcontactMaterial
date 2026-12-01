# NovKontakt — Material 3 Expressive rewrite

This project is a ground-up rewrite of the legacy `nvk.apk` (an old View-based
NovKontakte/VKontakte client) using **Jetpack Compose** and the newest
**Material 3 Expressive** design system (Compose Material3 1.4 / Compose BOM
2026.03.01).

The original APK had no source code, so the rewrite recreates its product
structure and screen flow with modern tooling and a contemporary UI. This
version **talks only to the custom backend found in the APK**. There is no
bundled sample data, no offline demo mode, and no fabricated people or posts;
areas the backend does not support show explicit empty states instead.

## Backend integration

Endpoints were recovered from the legacy `NCNet`/`NCAuth` smali and verified
against the live service:

- Base: `https://newcontact.reblox.vip` (legacy fallback `http://newcontact.reblox.vip:8080`)
- `POST /api/index.php?action=login` with `username`, `password`
- `POST /api/token.php` with `grant_type=password`, `username`, `password`
- `GET /api/index.php?action=<action>` for `get_profile`, `get_posts`,
  `get_dialogs`, `get_messages`, `get_friends`, `get_post_comments`, `search_users`
  (post comments are also embedded in each `get_posts` item)
- `POST /api/index.php?action=send_message` and `action=add_friend` (form field `friend_id`)
- `POST /dashboard/post.php` multipart composer with `message` and optional
  `image`, `audio` and `video` file parts
- `POST /dashboard/comment.php` for new comments
- `GET /api/router.php?access_token=...&method=friends.getRequests` for incoming requests
- `POST /api/router.php?access_token=...&method=friends.acceptRequest|friends.rejectRequest`
  with `user_id` in the form body (GET is rejected by the server)
- `GET /api/counters.php`
- `GET /dashboard/my_videos.php?sort=popular|date` and `/dashboard/video.php?id=<id>`
  (HTML pages; the video grid/detail is parsed from the server markup)
- `POST /dashboard/upload_video.php` multipart `csrf_token`, `title`,
  `description` and `video` fields (MP4/WebM/OGG); success redirects to the new
  `video.php?id=<id>`
- `POST /dashboard/profile.php` with the real `update_profile`, `update_music`
  and multipart `update_avatar` form fields
- `POST /dashboard/video.php?id=<id>&v=2` with `like=1` toggles a video like;
  the returned page carries the updated count and `like-btn liked` state
- Avatars: `/dashboard/avatars/<file>`, uploads: `/dashboard/uploads/<file>`,
  thumbnails: `/dashboard/thumbnails/<file>`

Auth uses the `PHPSESSID` cookie plus a bearer `access_token`; both are kept in
private app preferences. As in the legacy app, the login/password are also kept
after a successful sign-in so a new app process can silently start a fresh
server session when the old cookie expires. The password is encrypted with a
device-local Android Keystore key using a Keystore-generated GCM IV before
being saved; if the device keystore cannot encrypt it, login still succeeds
without saved credentials. Signing out removes the saved credentials, cookie
and token. Writes (posts with attachments, `send_message`, comments,
friend requests, video likes) go through the same backend and are never simulated
locally. If a
request fails, the app shows an error with a Copy action and leaves the UI
unchanged. The sign-in error also has a Copy button. The write paths were
verified live against the test account.

The saved session is restored on startup and across configuration changes, so
rotating the screen does not return to the login screen. When the server has
expired the session, the app re-authenticates with the saved credentials before
showing any login screen; only an invalid saved password or a failed network
retry falls back to manual login. The last complete data
set is kept in process memory and reused after rotation, so the feed, profile,
chats, messages, videos and search results do not reload when the Activity is
recreated. Navigation state, selected tab, search text and open post/chat/video
screens are also preserved.

Names and avatars in the feed, comments, chats, friends, search results and video
authors open a server-backed profile loaded from `get_profile&id=<id>`. The posts
payload omits comment avatars, so those are resolved from the same endpoint.
Verified and developer markers beside names use the server's `verified` and
`is_dev` fields on posts, and the real `img/verified.png` / `img/dev.png` markers
in the dashboard, friends, messages and profile HTML for every other surface.

Videos are uploaded through the real CSRF-protected `upload_video.php` form; the
returned `video.php` page is checked for the new video id and title before the
grid is refreshed. Friend requests are sent through `add_friend`; incoming requests are listed and
accepted/rejected through `router.php`. Profile name, status, favorite music and
the profile photo are saved through the real `dashboard/profile.php` forms. The
photo is posted as a multipart `avatar` file with `update_avatar=1`, then
verified against `get_profile` before the UI changes. The post composer submits
`post.php` as multipart form data, so a post can carry a photo, audio and a
video at the same time. Video attachments use a generated random file name; the
server automatically creates a Videos entry with that name and links it from
the post through `video_id`. Only posts with a valid positive `video_id` show a
video preview; posts without one show no video control. Attached photos are
shown as small thumbnails inside the post; tapping one opens the real image
fullscreen without cropping. Comment images embedded in server `message_html`
or posted as plain image links get the same small thumbnail and fullscreen
viewer. The saved post is re-read from `get_posts` before the feed changes. The
backend has no endpoint for a photo library, so the Photos tab is not shown.
The feed has no like counter because the server has no post likes. Removing
friends is also unavailable. Music has no player endpoint,
so there is no music screen; favorite music is editable only as profile text.
No placeholder content is shown.

The APK's `versionName` and `versionCode` are derived from the single
`appVersion` value in `app/build.gradle.kts`. GitHub release tag `vX.Y.Z` must
use the same `X.Y.Z`; the built APK is verified with `apkanalyzer` before it is
uploaded. The Settings screen also reads `BuildConfig.VERSION_NAME`, so the
displayed version always matches the installed APK.

## What was rewritten

| Legacy app (APK) | Rewrite |
| --- | --- |
| `Theme` + 9-patch drawables + custom title bar | `MaterialTheme` with Material 3 Expressive typography, shapes and tonal surfaces |
| `WelcomeActivity`, `AuthActivity` | Single expressive sign-in screen with gradient hero |
| `NewsfeedActivity`, news items | Server-backed feed with expressive post cards and real comments |
| `DialogsActivity`, `ChatActivity` | Server-backed conversation list and chat with real sending |
| `FriendsActivity`, friend requests | Friends tabs, search, accept/decline requests |
| Videos section | Server-backed video grid, real uploads, playback and real video likes |
| `ProfileActivity`, wall | Real profile counts, editable name/status/favorite music and server-backed wall preview |
| Menus / settings XML | Settings screen with theme mode, dynamic color toggle |
| `NewPostActivity`, comments | Composer with real photo/audio/video attachments, thumbnail previews with fullscreen image viewer, detail sheet with media playback |
| Search / photo viewer | Server-backed people search; unsupported photo library removed |

## Material 3 Expressive details

- **Color**: wallpaper-derived dynamic color on Android 12+, with a hand-tuned
  indigo/coral fallback palette for older devices or when dynamic color is off.
- **Typography**: bold display/headline scale with tighter tracking and generous
  line heights.
- **Shape**: extra-large rounded containers (28–36 dp), circular avatars and
  pill-shaped chips/buttons.
- **Motion**: spring-based interactions, animated message insertion and bottom
  sheets.
- **Components**: `NavigationBar` with tonal pill indicator, `ExtendedFloatingActionButton`,
  `FilterChip`, `Badge`, `ModalBottomSheet`, `Snackbar`, `Switch`.
- **Material You**: edge-to-edge content with system bar handling.

## Build

Requirements: JDK 17+, Android SDK platform 36 and build-tools 36.0.0.

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Open the project in Android Studio (Ladybug or newer) or build from the CLI.
`release` is signed with the default debug key so it can be installed directly
for demo purposes.

On `aarch64` hosts, AGP's Maven AAPT2 binary is `x86_64`; point AGP at a qemu
wrapper if resource processing fails to start:

```bash
./gradlew :app:assembleDebug \
  -Pandroid.aapt2FromMavenOverride=/path/to/aapt2-wrapper/aapt2
```

## Package

`com.novkontakt.expressive` — installed alongside the original app without a
signature conflict.
