# Changelog

All notable changes to the Bidinfluence AppLovin MAX adapter are documented here.

## [1.0.0] - 2026-12-21

### Added

- First Bidinfluence Android AppLovin MAX adapter release.
- Adapter runs on the direct Bidinfluence Android SDK **1.0.0** (`com.bidinfluence.sdk.BidinfluenceSDK`).
- Direct SDK sources are vendored in `sdk/` so this repository builds without an external checkout.
- Two adapter artifacts matching the direct SDK flavors:
  - `com.bidinfluence:applovin-bidinfluence-max-adapter-lite-no-video:1.0.0`
  - `com.bidinfluence:applovin-bidinfluence-max-adapter-full-video:1.0.0`
- MAX custom network class: `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`.
- Banner / MREC, interstitial, and rewarded mediation.
- Optional MAX server parameters: `app_id`, `user_id`, `auto_close`.
- Interstitial and rewarded preload through the direct SDK, so MAX load reports fill / no-fill.
- MAX privacy flags, Activity binding, banner display/click callbacks, and image interstitial close.

### Fixed

- Adapter no longer treats SDK initialize as ready before the async device-info callback.
- Banner and image interstitial callbacks are forwarded after the creative is actually rendered.
- Production SDK logging is no longer forced on.
