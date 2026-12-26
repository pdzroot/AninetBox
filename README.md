# AninetBox

Native Android app (Kotlin, Jetpack Compose, Media3, Room, DataStore) with a dark glass design and an icon-only
Home · Anime · Search · Download · Profile taskbar. Package `com.aninetbox.android`, Android 8.0+.

## Build
**GitHub:** on github.com, create `.github/workflows/build.yml` with the contents of `github-workflow-build.yml`. The *Build APK* workflow then uploads `AninetBox-debug-apk` under
Actions → the run → Artifacts.

**Local:** JDK 17 and Android SDK 35, then `./gradlew assembleDebug`
(APK in `app/build/outputs/apk/debug/`), or open the folder in Android Studio.

## Release APK
1. `keytool -genkeypair -v -keystore release.jks -alias aninetbox -keyalg RSA -keysize 2048 -validity 10000`
2. Create `keystore.properties` in the project root (both files are git-ignored):
   ```
   storeFile=release.jks
   storePassword=...
   keyAlias=aninetbox
   keyPassword=...
   ```
3. `./gradlew assembleRelease`

## Content and limits
| Content | Source | Playback / download |
|---|---|---|
| Anime info, seasons, search | AniList GraphQL | Official provider pages and trailers open in the app's WebView; provider sign-in, region and playback restrictions still apply |
| Free movies | Blender open films (CC BY) | In-app player, offline download |
| My Videos | HTTPS links you add (Explore → My Videos → +) | In-app player, offline download |

- `aninetboxapi.up.railway.app` is **not** used: it serves commercial titles from third-party hosts with no
  indication of a licence.
- AniList has no episode list for many titles and no dub/sub data, so none is shown.
- AniList watch links are provider web pages, not direct video files. AninetBox keeps them in its in-app WebView where the provider permits playback; it does not bypass DRM, sign-in, region blocks or embed restrictions.
- TV Shows (live action) has no data source, so that category is omitted. Cast is not implemented.
- The AniList URL is in `core/api/ApiConfig.kt`. AniList's terms restrict commercial use.

## Layout
`core/` API, network, database · `data/` repositories, open films, downloads · `domain/` models, use case ·
`navigation/` · `ui/` one package per screen plus `components/` and `theme/`. Dependencies are wired by hand in
`core/AppContainer.kt`.
