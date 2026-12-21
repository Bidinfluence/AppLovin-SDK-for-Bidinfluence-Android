# Releasing Bidinfluence AppLovin MAX adapter

## Version sources

| Item | Source | Example (1.0.0) |
|------|--------|-----------------|
| **Adapter Maven version** | `BidinfluenceAdapterVersion` env or default `1.0.0` | `1.0.0` |
| **Direct SDK version** | `BidinfluenceSdkVersion` / `BidinfluenceVersion` or default `1.0.0` | `1.0.0` |
| **Runtime adapter version** | `BidinfluenceMediationAdapter.getAdapterVersion()` | `1.0.0` |
| **Git tag** | `v` + version | `v1.0.0` |

Keep adapter and direct SDK versions aligned at **1.0.0** for this release.

The direct SDK sources live in `sdk/` of this repository. Maven consumers still depend on the published `com.bidinfluence:bidinfluence-sdk-*` artifacts. This repository publishes the adapter AARs.

## Pre-release checklist

- [ ] Direct SDK **1.0.0** artifacts are available locally or on Maven.
- [ ] `CHANGELOG.md` includes an entry for this version.
- [ ] `README.md` and `applovin-adapter/README.md` reference **1.0.0**.
- [ ] Default versions in `applovin-adapter/build.gradle.kts` and `version.properties` are `1.0.0`.
- [ ] `./gradlew clean :applovin-adapter:stageReleaseAars -PskipSigning=true` succeeds.
- [ ] **2** AAR files exist under `applovin-adapter/build/staged-aars/`:
  - `applovin-bidinfluence-max-adapter-lite-no-video-1.0.0.aar`
  - `applovin-bidinfluence-max-adapter-full-video-1.0.0.aar`
- [ ] Adapter POMs: lite → `bidinfluence-sdk-lite-no-video`, full → `bidinfluence-sdk-full-video`.
- [ ] MAX Dashboard class: `com.applovin.mediation.adapters.BidinfluenceMediationAdapter`.

## Build release AARs locally

```bash
export BidinfluenceAdapterVersion=1.0.0
export BidinfluenceSdkVersion=1.0.0
./gradlew clean :applovin-adapter:stageReleaseAars -PskipSigning=true --no-daemon
ls -la applovin-adapter/build/staged-aars/
```

## Publish to Maven Central

Requires `mavenCentralUsername`, `mavenCentralPassword`, and GPG signing (`useGpgCmd()`). Use `-PskipSigning=true` only for local dry runs.

Publish the direct SDK variants first, then:

```bash
export BidinfluenceAdapterVersion=1.0.0
export BidinfluenceSdkVersion=1.0.0
./gradlew \
  :applovin-adapter:publishLiteNoVideoReleasePublicationToCentralRepository \
  :applovin-adapter:publishFullVideoReleasePublicationToCentralRepository \
  --no-daemon
```
