# Bidinfluence MAX adapter — error handling

**Adapter 1.0.0** · **Direct SDK 1.0.0**

The adapter forwards `AdCallback.onAdFailed(placementId, errorCode, errorMessage)` from the direct Bidinfluence SDK to MAX load/display failed callbacks.

SDK 1.0.0 error codes are defined by the direct SDK. Common values used by this adapter:

| Code | Meaning |
|------|---------|
| **-1** | Unknown / unclassified SDK failure |
| **-2** | Video ads disabled in `SDKConfig` (`videoAdsEnabled=false`) |
| **-3** | Video ads not supported in the lite-no-video SDK artifact |

Banner, interstitial, and rewarded load failures are reported on MAX **load**. Display failures after a successful load are reported on MAX **show**.

MAX adapter-level failures:

| MAX error | When |
|-----------|------|
| `NOT_INITIALIZED` | Adapter init did not complete successfully |
| `INVALID_CONFIGURATION` | Empty placement id, or video requested on the lite adapter |
| `INVALID_LOAD_STATE` | Show called without a matching successful load |
