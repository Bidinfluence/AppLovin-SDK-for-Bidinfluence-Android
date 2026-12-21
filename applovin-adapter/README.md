# Bidinfluence + AppLovin MAX Integration

**Adapter version 1.0.0** · Maven group `com.bidinfluence` (`v1.0.0`)

AppLovin MAX mediation adapter for the **direct** Bidinfluence Android SDK **1.0.0**.

**Related docs:** [Main README](../README.md) · [CHANGELOG](../CHANGELOG.md) · [RELEASE](../RELEASE.md)  
**Direct SDK:** https://github.com/Bidinfluence/bidinfluence-sdk-android

## Requirements

- **Android** minSdk 24+
- **AppLovin MAX SDK** 13.0.0+
- **Direct SDK** `com.bidinfluence:bidinfluence-sdk-*:1.0.0`
- **One** Bidinfluence adapter artifact at **1.0.0**
- AppLovin **SDK Key** and **Ad Units**
- A MAX **Placement ID** per ad unit. Server parameter **`app_id`** is optional.

## Android AAR modes

Pick **one** adapter artifact. Each depends on the matching direct SDK runtime via Maven POM.

| Mode | Maven artifact | Video support |
|------|----------------|---------------|
| **LiteNoVideo** | `com.bidinfluence:applovin-bidinfluence-max-adapter-lite-no-video:1.0.0` | Banner / static image only |
| **FullWithVideo** | `com.bidinfluence:applovin-bidinfluence-max-adapter-full-video:1.0.0` | VAST via Media3 / IMA |

**MAX Dashboard adapter class** (both modes): `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`

## Add the Adapter

```groovy
repositories {
    google()
    mavenCentral()
}

dependencies {
    implementation 'com.applovin:applovin-sdk:13.0.0@aar'
    implementation 'com.bidinfluence:applovin-bidinfluence-max-adapter-full-video:1.0.0@aar'
}
```

Local AAR:

```bash
export BidinfluenceAdapterVersion=1.0.0
./gradlew :applovin-adapter:stageReleaseAars -PskipSigning=true
# applovin-adapter/build/staged-aars/applovin-bidinfluence-max-adapter-*-1.0.0.aar
```

When using local adapter AARs, also add the matching direct SDK AAR unless Maven resolves it.

## AppLovin MAX Dashboard Setup

1. Open the **AppLovin MAX Dashboard** and select your app.
2. Go to **MAX → Mediation → Manage → Networks**.
3. Add a **Custom Network**:
   - **Network Type**: **SDK**
   - **Name**: `Bidinfluence`
   - **Android Adapter Class Name**: `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`
4. Enable **Bidinfluence** on each ad unit and set the **Placement ID**.

## MAX Parameters

- **Android Adapter Class Name**: `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`
- **`app_id`** (optional): passed to `SDKConfig.Builder.appId(...)` when set.
- **Placement ID**: Bidinfluence placement used for the MAX ad unit request.
- **`user_id` / `userId`** (optional): passed to `SDKConfig.Builder.userId(...)`.
- **`auto_close`** (optional; alias `autoClose`): `true` or `false`. Default **`false`**.
- **`request_authority` / `ssp_host`**: ignored. SDK 1.0.0 uses `ssp-bcc-ads.com`.

## Adapter behavior (1.0.0)

| MAX API | Direct SDK call | Notes |
|---------|-----------------|--------|
| Interstitial load | `loadInterstitialAd` | Prefetches image or video creative; no-fill on load |
| Interstitial show | `showInterstitialVideoAd` or `showImageAd` | Displays the cached fill |
| Rewarded load | `loadRewardedAd` | Full-video adapter only |
| Rewarded show | `showRewardedVideoAd` | Reward only on `onUserRewarded` |
| Banner / MREC | `getImageAdView` | Waits for the real SDK load/display/click callbacks |
| Privacy | `hasUserConsent` / `isDoNotSell` / `isAgeRestrictedUser` | Mapped into SDK config and runtime overrides |
| Logging | MAX verbose logging | SDK logging stays off unless MAX verbose logging is on |
| Native | **Not supported** | Use the direct SDK outside MAX |
| Signal collection | Adapter JSON | SDK version + adapter version; no PII |

The full-video adapter initializes the SDK with `videoAdsEnabled(true)`. The lite adapter initializes with `videoAdsEnabled(false)`.

## Release

- **Artifacts:** `com.bidinfluence:applovin-bidinfluence-max-adapter-*` at **1.0.0**
- **Version source:** `BidinfluenceAdapterVersion` env var, default `1.0.0`
- **Full maintainer guide:** [RELEASE.md](../RELEASE.md)
