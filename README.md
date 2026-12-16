![](logo/android-klipy.png)

# Klipy Android SDK

[License: Apache-2.0](LICENSE.md)

An Android SDK wrapping the [Klipy](https://klipy.com) API to drop a GIF, Sticker, Clip, or Meme into your Android app with a single SDK.

Latest platform references:
- Docs: [docs.klipy.com](https://docs.klipy.com)
- API keys / production access: [partner.klipy.com](https://partner.klipy.com/api-keys)
- Attribution notice: [NOTICE](NOTICE)
- Release history: [CHANGELOG.md](CHANGELOG.md)

---

## Installation

1. Add the JitPack repository to your project:
```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
   repositories {
       google()
       mavenCentral()
       maven("https://jitpack.io")
   }
}
```

2. Add the dependency with latest version:
```kotlin
// app/build.gradle.kts
dependencies {
    implementation("com.github.Cortlandd.klipy-android-sdk:klipy:0.1.15")
    // If you want the ready-made picker fragment, klipy-ui already depends on klipy.
    implementation("com.github.Cortlandd.klipy-android-sdk:klipy-ui:0.1.15")
}
```
Or
```kotlin
dependencies {
    // Core SDK
    implementation(project(":klipy"))

    // Optional UI layer: picker dialog, adapter, etc.
    implementation(project(":klipy-ui"))
}
```

For JitPack, this repo publishes `klipy` and `klipy-ui` as module artifacts, so the correct coordinates use:

`com.github.Cortlandd.klipy-android-sdk:<module>:<version>`

For the included sample apps, set your API key in `~/.gradle/gradle.properties`:
```properties
KLIPY_API_KEY=your_klipy_app_key
```

The SDK also sends a standard `User-Agent` header on API requests so Klipy can identify traffic coming from this community-maintained Android SDK. By default it uses:

`klipy-android-sdk (Android; community SDK)`

When the device exposes a browser/WebView user agent, the SDK appends it after that identifier for compatibility with Klipy's advertisement and diagnostics flows.

## Preserving your app's customer identity

Use one client-wide installation ID for feeds, Recents and media actions. To keep
advertising-ID collection disabled in an existing app:

```kotlin
val repository = KlipySdk.create(
    context = context,
    apiKey = appKey,
    config = KlipyClientConfig(
        customerId = persistedInstallationUuid,
        collectAdvertisingId = false
    )
)
```

This avoids reading Android ID when a customer ID is supplied and avoids querying
the advertising-ID service when disabled. Existing factory calls retain their
previous defaults. The SDK no longer invents birth year, gender or app version.

## API environments

The explicit-root overload added in `0.1.15` supports a Playground client with its matching key:

```kotlin
val playgroundRepository = KlipySdk.create(
    context = context,
    apiKey = playgroundAppKey,
    baseApiUrl = "https://api-playground.klipy.com/api/v1/",
    config = KlipyClientConfig(collectAdvertisingId = false)
)
```

The root excludes the key and may include a trailing slash. Each repository keeps its own
root, key, and caches. Existing factory calls continue to use
`https://api.klipy.com/api/v1/` and preserve their current signatures.

## API response compatibility

Category responses can contain either a string array or an object containing
`locale` and category records. The SDK accepts both formats. String categories use
the same label and search query and have no preview image; structured records keep
their separate labels, queries and preview URLs. Unknown extra fields are ignored.

Failed media requests leave the next page available for retry rather than skipping
it or permanently ending pagination. Explicit `result: false`, missing media data,
and malformed category responses return a failed `Result`; a valid empty list is
still a successful response. Coroutine cancellation propagates to the caller.

Clip responses support both legacy media fields and current thumbnail/video fields. Item
lookup sends IDs or slugs, omitting the unused parameter. Share, view, report, and recent-hide
calls also reject explicit unsuccessful or malformed action results.

## Testing local ad-renderer changes

The core `klipy` module fetches media. `klipy-ui` and the conversation sample render
ads through `ads-android`. Their normal dependency is now the published `1.1.4`;
that does not include the unpublished `1.1.5-routing.2` candidate by itself.

To compile this SDK and both samples against a local renderer checkout:

```sh
./gradlew :klipy:testDebugUnitTest :klipy-ui:testDebugUnitTest \
  :app:assembleDebug :demo:assembleDebug \
  -PklipyAdsSource=/absolute/path/to/ads-android -PklipyLocalQa=true
```

For repeated local builds, put `klipyAdsSource=/absolute/path/to/ads-android` in
ignored `ads-local.properties`. Command-line `-PklipyAdsSource=...` takes precedence;
an explicitly empty `-PklipyAdsSource=` selects the published dependency instead.
Do not commit machine-specific paths or publish a binary built with a private local
source override as if its dependencies were already released.

The local checkout must include its sibling renderer module/dependencies. The
composite substitutes `com.gitlab.kikliko:ads-android` with local source; it does not
publish a new version. AGP versions must match (this checkout uses 8.13.0/Gradle 8.13).
QA labels are **Klipy SDK Picker (Local Ads)** and **Klipy SDK Chat (Local Ads)**;
their package IDs end in `.localads`. Normal installations retain their IDs/labels.

`KlipyInlineAd` and `KlipyInlineAdView` share a retained document host. Dimensions
are dp; RecyclerView pixels are converted once. The host selects inline-HTML vs
HTTPS-source loading, updates viewport size without reloading identical content,
and releases its renderer on disposal. Compose hosts key slots by media identity so a
new ad/auction cannot inherit a previous document merely because its URL matches.
Recycler bindings reject queued callbacks
from an older item. They retain the renderer's default intentional-tap/navigation
policy; no script bridge or automatic-navigation exception is added here.

These UI changes do not install MRAID support into GIFWebView. Experimental
MraidAdView remains a separate renderer in the local ads candidate. Full MRAID,
partner keyboard conformance and the optional automatic-mode timer limitation
remain separate validation work. Candidate link formats are available only when
the corresponding local ads SDK is actually included in the consuming APK.

## Migrating From Tenor

Klipy's live migration guidance is straightforward:

1. Create your app key in the [Partner Panel](https://partner.klipy.com/api-keys).
2. Replace the old `tenor.googleapis.com` host with Klipy's `api.klipy.com` endpoints.
3. Add Klipy attribution using the current [branding assets](https://drive.google.com/drive/u/3/folders/1ix5_5221kgbJHPqhCxwPsqHlHexhQP2w).
4. Request production access in the Partner Panel when you're ready to go live.

For Android SDK users, the practical API mapping looks like this:

- Tenor-style search/trending calls should now target `https://api.klipy.com/api/v1/{app_key}/...`.
- Search and trending requests use `customer_id`; this SDK now defaults it to the device identifier and lets you override it explicitly.
- Klipy's current docs expose `locale`, `content_filter`, and `format_filter` on supported endpoints, and the SDK now surfaces those as typed request options.
- Share trigger requests can include the originating search query so search-based shares stay attributable.

Helpful live references:
- [Klipy Docs](https://docs.klipy.com)
- [Klipy's Tenor migration guide](https://docs.klipy.com/migrate-from-tenor/search)
- [GIF Search API reference](https://docs.klipy.com/gifs-api/gifs-search-api)
- [Android WebView ads docs](https://docs.klipy.com/advertisements/android-webview-sdk)

## Basic Sample App Module Screenshots
| Default State        | Search Screen          | Gif Results            | Sticker Results        | Clip Results           | Displaying selection   |
|----------------------|------------------------|------------------------|------------------------|------------------------|------------------------|
| ![](samples/img.png) | ![](samples/img_1.png) | ![](samples/img_2.png) | ![](samples/img_3.png) | ![](samples/img_4.png) | ![](samples/img_5.png) |

| Sample Video                              |
|-------------------------------------------|
| ![SAMPLE VIDEO](samples/sample_video.mp4) |

## Basic Sample Demo Module Screenshots

| Default chat list         | Display conversation        | Tapping the grid icon opens KlipyTray | Gif selection displaying in conversation | Show preview of selection   |
|---------------------------|-----------------------------|---------------------------------------|------------------------------------------|-----------------------------|
| ![](samples/demo/img.png) | ![](samples/demo/img_1.png) | ![](samples/demo/img_2.png)           | ![](samples/demo/img_3.png)              | ![](samples/demo/img_4.png) |

## Quick Start

1. Option 1: Configure once (recommended if you're already using the core SDK)
```kotlin
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val repo = KlipySdk.create(
            context = this,
            apiKey = "KLIPY_API_KEY",
            enableLogging = true
        )

        KlipyUi.configure(repo)
    }
}
```

2. Show the picker in a Fragment (works with Option 1 above, or the picker-only setup below)
```kotlin
class ChatFragment : Fragment(R.layout.fragment_chat), KlipyPickerListener {

    private fun openKlipyPicker() {
        val config = KlipyPickerConfig(
            mediaTypes = listOf(MediaType.GIF, MediaType.STICKER, MediaType.CLIP),
            showRecents = true,
            showTrending = true,
            showSearch = true,
            showConfirmationScreen = true,
            itemSpacingDp = 2,
            initialMediaType = MediaType.GIF
        )

        val dialog = KlipyPickerDialogFragment.newInstance(config).apply {
            listener = this@ChatFragment
        }

        dialog.show(childFragmentManager, "klipy_picker")
    }

    override fun onMediaSelected(item: MediaItem, searchTerm: String?) {
        // Send the selected item in your chat:
        // - item.mediaType (GIF/STICKER/CLIP/AD)
        // - item.lowQualityMetaData / highQualityMetaData
        // - filter out ads with item.isAD()
    }

    override fun onDismissed(lastContentType: MediaType?) {
        // Optional: do something when the sheet is dismissed
    }

    override fun didSearchTerm(term: String) {
        // Optional: observe search terms
    }
}
```

If you don't want to configure `KlipyUi` globally, you can also open the picker by passing your API key directly.

### Alternative: show the picker without global configuration

If you don't want to call `KlipyUi.configure(repo)` in your `Application`, you can pass your
Klipy API key directly to the picker fragment:

```kotlin
val dialog = KlipyPickerDialogFragment.newInstance(
    config = config,
    apiKey = "KLIPY_API_KEY",
    enableLogging = true
).apply {
    listener = this@ChatFragment
}

dialog.show(childFragmentManager, "klipy_picker")
```

3. Rendering media
   You decide how to render the MediaItem:
```kotlin
Glide.with(imageView)
    .asGif()
    .load(item.highQualityMetaData?.url ?: item.lowQualityMetaData?.url)
    .into(imageView)
```

4. Optional request tuning for migration-sensitive integrations
```kotlin
val gifs = repo.search(
    mediaType = MediaType.GIF,
    query = "celebration",
    options = MediaRequestOptions(
        customerId = currentUser.id,
        locale = "us",
        contentFilter = ContentFilter.LOW,
        formatFilter = linkedSetOf(MediaFormat.GIF, MediaFormat.WEBP)
    )
)

repo.triggerShare(
    mediaType = MediaType.GIF,
    slug = selectedItem.id,
    options = ShareTriggerOptions(
        customerId = currentUser.id,
        searchQuery = "celebration"
    )
)
```

# Using the UI Picker (klipy-ui)
klipy-ui ships a ready-made picker for apps that want a drop-in Klipy experience:
- Implemented as a BottomSheetDialogFragment.
- Supports GIFs, stickers, clips, memes, and inline ads returned by Klipy.
- Search-on-submit with optional shell search visibility.
- Optional confirmation before selecting normal media.
- Infinite scroll / paging with a Compose-based masonry content surface inside a Fragment-friendly sheet.
- Still usable from any Fragment-based app; hosts do not need to be Compose-first.

Typical usage from a Fragment:
```kotlin
private fun openKlipyPicker() {
    val config = KlipyPickerConfig(
        showRecents = true,
        showTrending = true,
        showSearch = true,
        showConfirmationScreen = false,
        itemSpacingDp = 1
    )

    val dialog = KlipyPickerDialogFragment.newInstance(config)
    dialog.listener = object : KlipyPickerListener {

        override fun onMediaSelected(item: MediaItem, searchTerm: String?) {
            // Handle selection (GIF, sticker, or clip)
        }

        override fun onDismissed(lastContentType: MediaType?) {
            // Optional: handle dismiss
        }

        override fun didSearchTerm(term: String) {
            // Optional: observe terms being searched
        }
    }

    dialog.show(childFragmentManager, "klipy_picker")
}
```

You can then render the selected MediaItem however you like (e.g., Glide for GIFs/stickers, VideoView/ExoPlayer for clips, or Compose wrappers in your own app).

---

# API Surface (1.0)
### Public core types:
- com.klipy.sdk.KlipySdk
- com.klipy.sdk.KlipyRepository
- com.klipy.sdk.model.MediaType
- com.klipy.sdk.model.MediaItem
- com.klipy.sdk.model.Category
- com.klipy.sdk.model.MediaData
- com.klipy.sdk.model.ContentFilter
- com.klipy.sdk.model.MediaFormat
- com.klipy.sdk.model.MediaRequestOptions
- com.klipy.sdk.model.ShareTriggerOptions
- fun MediaType.singularName()
- fun MediaItem.isAD()
### Public UI types:
- com.klipy.klipy_ui.KlipyUi
- com.klipy.klipy_ui.KlipyPickerConfig
- com.klipy.klipy_ui.KlipyPickerDialogFragment
- com.klipy.klipy_ui.KlipyPickerListener
  Everything under com.klipy.sdk.data and KlipyMediaAdapter is internal implementation detail.

---

You find an issue, open an issue

# FAQ
Q: Do I have to use the UI module?

A: No. You can use `KlipySdk.create(...)` + `KlipyRepository` directly and build a custom UI on top of `MediaItem`.
