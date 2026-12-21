package com.bidinfluence.sdk.ads;

/**
 * Distinguishes interstitial VAST from rewarded VAST for callback rules (e.g. {@code onUserRewarded}).
 */
public enum VideoAdFormat {
    INTERSTITIAL,
    REWARDED,
    /** In-feed / outstream embedded video (autoplay when visible). */
    OUTSTREAM
}
