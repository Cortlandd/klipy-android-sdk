# Changelog

This changelog tracks the Klipy Android SDK release history and the commit-level changes that shipped in each version.

## [Unreleased]

## [0.1.15] - 2026-12-15

- Add an explicit API-root factory overload for Playground or other API roots, while preserving
  both existing factory signatures and their Production defaults.
- Decode current clip thumbnail and video fields alongside legacy clip responses, preserving
  the existing clip DTO constructor and copy signatures.
- Omit unused item-lookup query parameters and reject requests combining IDs with slugs.
- Treat explicit unsuccessful or malformed mutation results as failures while preserving
  legacy acknowledgements, HTTP/transport errors, and cancellation behavior.
- Verify every media endpoint's request contract across all four media families and both API
  environments, and replay captured live read responses through SDK decoding and mapping.

## [0.1.14] - 2026-12-04

- Add client-wide customer identity and an advertising-ID opt-out while preserving the existing factory overload.
- Stop supplying invented birth year, gender and app-version values in ad requests.
- Configure explicit Maven publications and JDK 17 JitPack builds for both SDK modules.
- Accept both observed category API response formats: legacy string arrays and structured category records.
- Retry failed media pages without skipping pages or permanently disabling pagination.
- Return explicit API failures/incomplete payloads as errors, preserve valid empty responses, and propagate coroutine cancellation.
- Run both core and UI unit suites in CI against the published renderer dependency.
- Replace the conversation benchmark's failing hard-coded campaign seed with a self-contained, labeled test ad and intentional HTTPS anchor.
- Update the UI/sample ad dependency from `ads-android 1.0.0` to the published `1.1.4`.
- Add optional `klipyAdsSource` composite-build wiring to test unpublished local renderer changes with transitive dependencies.
- Share one retained inline-ad host across the picker, RecyclerView cells and conversation sample; preserve documents during recomposition/viewport updates and release them on disposal.
- Handle inline HTML and HTTPS source URLs consistently, and avoid converting RecyclerView pixel dimensions to dp twice.
- Reject stale queued ad/image callbacks after a cell is rebound or recycled.
- Add opt-in, separately named SDK sample QA installations and on-device ad-host regression coverage.

## [0.1.13] - 2026-05-17

- Add richer picker configuration with search visibility, selection confirmation, and item spacing controls.
- Upgrade the sample app into a stronger picker benchmark surface with toggles for the new picker options.
- Simplify the public SDK setup by removing the configurable `baseApiUrl` option.
- Add a dedicated `Docs.md` integration guide with Activity, picker, tray, and inline ads examples.
- Update the published SDK version references to `0.1.13`.

## [0.1.12] - 2026-04-13

- Add the Klipy test API key as the committed sample app fallback.
  Commit: `13b3552`
- Fix the README JitPack coordinates for `klipy` and `klipy-ui`.
  Commit: `4898bce`
- Speed up picker grid rendering by preferring lightweight preview assets and bitmap thumbnails.
  Commit: `643ebd7`
- Update the published SDK version references to `0.1.12`.

## [0.1.11] - 2026-04-11

- Debounce picker searches while typing and handle Enter consistently.
  Commit: `f52914e`

## [0.1.10] - 2026-04-11

- Add a changelog file for SDK releases and in-progress changes.
  Commit: `99c641b`
- Allow the picker search field to submit when Enter is pressed.
  Commit: `402b07d`
- Remove the Material theme requirement from the picker retry button.
  Commit: `69fb8fa`

## [0.1.9] - 2026-04-11

- Show a dedicated offline state when the picker cannot reach Klipy.
  Commit: `42a5335`
- Update the published SDK version references to `0.1.9`.
  Commit: `5066e52`

## [0.1.8] - 2026-04-11

- Add a sticky Powered by Klipy footer to the Android picker.
  Commit: `516e395`
- Update the published SDK version references to `0.1.8`.
  Commit: `6a609ff`

## [0.1.7] - 2026-04-10

- Fix the GitHub build by making the Gradle wrapper executable.
  Commit: `bcef6ec`
- Update the published SDK version references to `0.1.7`.
  Commit: `8474828`

## [0.1.6] - 2026-04-10

- Replace the custom project license with Apache 2.0 and add a NOTICE file.
  Commit: `de6e4e0`
- Harden media item mapping against incomplete Klipy API payloads.
  Commit: `47c2147`
- Add continuous verification for the SDK and remove unused core library themes.
  Commit: `6b7b45a`
- Update the public dependency references to version `0.1.6`.
  Commit: `69c4da0`

## [0.1.5] - 2026-04-10

- Align the Android SDK with the current Klipy API contract.
  Commit: `9b88f28`
- Document the current Tenor-to-Klipy migration flow in the README.
  Commit: `a6e69d0`
- Remove the stale Giphy dependency entry from the version catalog.
  Commit: `8e35a46`
- Update the sample apps to use the current Klipy SDK integration pattern.
  Commit: `3847bd0`
- Remove hardcoded sample API keys before the production release.
  Commit: `1a36f3c`
- Replace the MIT license with an attribution-required custom license.
  Commit: `51504e6`
- Update the published SDK version references to `0.1.5`.
  Commit: `110672e`

## [0.1.4]

- Remove usage of my personal architecture library.
  Commit: `9def95b`

## [0.1.3]

- Update implementation flow.
  Commit: `30f50a3`

## [0.1.0] through [0.1.2]

- These early releases predate the structured changelog.
