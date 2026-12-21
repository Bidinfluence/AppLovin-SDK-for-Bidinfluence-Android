# Bidinfluence AppLovin MAX adapter for Android

**Adapter 1.0.0** · **Direct SDK 1.0.0** (`v1.0.0`)

AppLovin MAX mediation adapter for the **direct** Bidinfluence Android SDK.

This repository includes the direct SDK sources in `sdk/` and builds the adapter against that module. Runtime Maven consumers still receive the matching SDK artifact transitively:

- GitHub SDK: https://github.com/Bidinfluence/bidinfluence-sdk-android
- Maven: `com.bidinfluence:bidinfluence-sdk-full-video:1.0.0` or `com.bidinfluence:bidinfluence-sdk-lite-no-video:1.0.0`

Pick **one** adapter artifact for your video mode. The adapter POM pulls the matching SDK artifact transitively.

**Docs:** [CHANGELOG.md](CHANGELOG.md) · [RELEASE.md](RELEASE.md) · [AppLovin MAX adapter](applovin-adapter/README.md)

## Requirements

- **Android** minSdk **24+**
- **Gradle** with `google()` and `mavenCentral()`
- **AppLovin MAX:** `com.applovin:applovin-sdk` **13.0.x** (adapter built against 13.0.0)
- **Direct SDK:** Bidinfluence Android SDK **1.0.0**
- **Adapter:** one of `com.bidinfluence:applovin-bidinfluence-max-adapter-*` at **1.0.0**
- **JDK 17** and **Android SDK** for building this repo
- **Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`

In MAX, set the **Placement ID** per ad unit. Server parameter **`app_id`** is optional.

---

## AppLovin MAX — installing the adapter

Add **AppLovin MAX** and **one** Bidinfluence adapter line. Do **not** add a separate core SDK dependency unless you need the direct SDK APIs in the same app — the adapter POM pulls the matching SDK artifact transitively.

**Kotlin (`build.gradle.kts`) — FullWithVideo example:**

```kotlin
dependencies {
    implementation("com.applovin:applovin-sdk:13.0.0@aar")
    implementation("com.bidinfluence:applovin-bidinfluence-max-adapter-full-video:1.0.0@aar")
}
```

**Groovy (`build.gradle`) — FullWithVideo example:**

```groovy
dependencies {
    implementation 'com.applovin:applovin-sdk:13.0.0@aar'
    implementation 'com.bidinfluence:applovin-bidinfluence-max-adapter-full-video:1.0.0@aar'
}
```

If Maven does not resolve the adapter or SDK yet, build this repository locally. The adapter compiles against the vendored `sdk/` module, which includes preload, Activity binding, and privacy override APIs.

---

## MAX Dashboard

Follow AppLovin’s guide for custom SDK networks:  
[Integrating custom SDK networks](https://support.axon.ai/en/max/mediated-network-guides/integrating-custom-sdk-networks/)

1. Open your app in the **AppLovin MAX Dashboard**.
2. Go to **MAX → Mediation → Manage → Networks**.
3. Add a **Custom Network**:
   - **Network Type:** SDK
   - **Name:** Bidinfluence
   - **Android Adapter Class Name:** `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`
4. Go to **MAX → Mediation → Manage → Ad Units**, enable **Bidinfluence**, and set **Placement ID**.

**Connection checklist**

- Adapter class: `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`.
- **Placement ID** is the Bidinfluence placement id sent on the SSP request.
- **`app_id`** is optional. Empty does not block init.
- SDK 1.0.0 uses the built-in SSP host `ssp-bcc-ads.com`. `request_authority` / `ssp_host` are ignored.
- Full-video adapter sets `SDKConfig.Builder.videoAdsEnabled(true)`. Lite adapter keeps video disabled.
- Rewarded reward is only `onUserRewarded`.

---

## MAX parameters

| Field | Value |
|--------|--------|
| **Android Adapter Class Name** | `com.applovin.mediation.adapters.BidinfluenceMediationAdapter` |
| **`app_id` (Server Parameters)** | Optional. Passed to `SDKConfig.Builder.appId(...)` when set. |
| **Placement ID** | Bidinfluence placement id for that MAX ad unit. |
| **`user_id` / `userId`** | Optional publisher user id. |
| **`auto_close` / `autoClose`** | Optional. `true` or `false`. Default **`false`**. |

---

## Supported ad formats

Banner, MREC, Interstitial, Rewarded.

| MAX format | Adapter behavior | Reward |
|------------|------------------|--------|
| Interstitial | Load prefetches the creative; show displays the cached fill | Never |
| Rewarded | Load prefetches the rewarded video; show displays the cached fill | Only on `onUserRewarded` |
| Banner / MREC | `BidinfluenceSDK.getImageAdView`; display and click forwarded to MAX | — |
| Native | **Not supported** via MAX adapter in 1.0.0 | — |

Interstitial and rewarded no-fill is reported on MAX **load**. The adapter maps MAX privacy flags, binds the current Activity, and keeps SDK logging off unless MAX verbose logging is enabled.

Use the standalone Bidinfluence SDK (`getNativeAdView`) for native outside MAX.

---

## Android AAR modes

The direct SDK and this adapter are published in **two** variants.

| Mode | Adapter Maven artifact | Core SDK artifact | Video |
|------|------------------------|-------------------|-------|
| **LiteNoVideo** | `applovin-bidinfluence-max-adapter-lite-no-video` | `bidinfluence-sdk-lite-no-video` | No |
| **FullWithVideo** | `applovin-bidinfluence-max-adapter-full-video` | `bidinfluence-sdk-full-video` | VAST via Media3 / IMA |

**Gradle dependency examples** (version **1.0.0**):

```kotlin
implementation("com.bidinfluence:applovin-bidinfluence-max-adapter-lite-no-video:1.0.0@aar")
implementation("com.bidinfluence:applovin-bidinfluence-max-adapter-full-video:1.0.0@aar")
```

**MAX Dashboard adapter class** remains `com.applovin.mediation.adapters.BidinfluenceMediationAdapter` for both modes.

---

## Runtime behavior

Use your usual **MAX APIs**. The adapter initializes `BidinfluenceSDK` inside **`BidinfluenceMediationAdapter.initialize`**. You do **not** need to call **`BidinfluenceSDK.initialize(...)`** in app code **for MAX mediation only**.

If you also use **BidinfluenceSDK directly** in the same app, initialize once. The adapter reuses an already initialized SDK.

Direct SDK docs and the sample app live in the standalone SDK repositories. This adapter repository vendors the SDK module used at build time.

---

## Local build

This repository vendors the direct SDK in `sdk/`.

```bash
export BidinfluenceAdapterVersion=1.0.0
export BidinfluenceSdkVersion=1.0.0
./gradlew clean :applovin-adapter:stageReleaseAars -PskipSigning=true
# applovin-adapter/build/staged-aars/
```

---

## Build and publish (maintainers)

See **[RELEASE.md](RELEASE.md)**.

```bash
export BidinfluenceAdapterVersion=1.0.0
export BidinfluenceSdkVersion=1.0.0
./gradlew :applovin-adapter:publishLiteNoVideoReleasePublicationToCentralRepository \
  :applovin-adapter:publishFullVideoReleasePublicationToCentralRepository \
  --no-daemon
```

Publish the direct SDK **1.0.0** artifacts first.

---

## Platform

- **minSdk** 24 · **Java** 11+

**AndroidManifest.xml:**

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```
