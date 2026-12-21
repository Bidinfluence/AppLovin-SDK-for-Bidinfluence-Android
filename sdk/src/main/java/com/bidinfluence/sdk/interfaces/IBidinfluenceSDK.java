package com.bidinfluence.sdk.interfaces;

import android.content.Context;

import com.bidinfluence.sdk.config.SDKConfig;
import com.bidinfluence.sdk.models.enums.AdPosition;

import android.view.View;

/**
 * Main interface for Bidinfluence SDK
 * This interface provides all the methods needed by external applications
 * to initialize and use the SDK for displaying ads
 */
public interface IBidinfluenceSDK {

    /**
     * Initialize the SDK with required parameters
     *
     * @param context Application context
     * @param config  SDK configuration object
     */
    void initialize(Context context, SDKConfig config);

    /**
     * Show image ad - display mode determined by response position
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     */
    void showImageAd(String placementId, AdCallback callback);

    /**
     * Prefetch an image / static interstitial creative without displaying it.
     */
    void loadImageAd(String placementId, AdCallback callback);

    /**
     * Prefetch an interstitial creative. {@code imageCreative} selects the image SSP path;
     * otherwise the video interstitial path is used.
     */
    void loadInterstitialAd(String placementId, boolean imageCreative, AdCallback callback);

    /**
     * Prefetch a rewarded video creative without displaying it.
     */
    void loadRewardedAd(String placementId, AdCallback callback);

    /**
     * Bind the Activity that should host fullscreen / overlay ads.
     * Safe to call after {@link #initialize(Context, SDKConfig)} with an Application context.
     */
    void setDisplayActivity(android.app.Activity activity);

    /**
     * Apply mediation privacy flags after initialize. {@code null} keeps the current resolved value
     * for that field.
     */
    void setPrivacyOverrides(Boolean hasUserConsent, Boolean doNotSell, Boolean coppa);

    /**
     * Show video ad - display mode determined by response position
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     */
    void showVideoAd(String placementId, AdCallback callback);

    /**
     * Full-screen or windowed interstitial VAST; never invokes {@link AdCallback#onUserRewarded(String)}.
     */
    void showInterstitialVideoAd(String placementId, AdCallback callback);

    /**
     * Rewarded VAST; {@link AdCallback#onUserRewarded(String)} only after full playback completion.
     */
    void showRewardedVideoAd(String placementId, AdCallback callback);

    /**
     * Debug-only inline VAST as rewarded (requires SDK debug mode).
     */
    void debugPresentRewardedVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            AdCallback callback);

    /**
     * Debug-only inline VAST as interstitial (requires SDK debug mode).
     */
    void debugPresentInterstitialVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            AdCallback callback);

    void showSkippableVideoAd(String placementId, AdCallback callback);

    /**
     * Show native ad - display mode determined by response position
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     */
    void showNativeAd(String placementId, AdCallback callback);

    /**
     * Get image ad view for integration into layouts (no dialog)
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     * @return View that can be added to any layout
     */
    View getImageAdView(String placementId, AdCallback callback);

    /**
     * Get video ad view for integration into layouts (no dialog)
     */
    View getVideoAdView(String placementId, AdCallback callback);

    /**
     * In-feed outstream video view: autoplay when visible, pause when off-screen.
     */
    View getOutstreamVideoAdView(String placementId, AdCallback callback);

    /**
     * Get native ad view for integration into layouts (no dialog)
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     * @return View that can be added to any layout
     */
    View getNativeAdView(String placementId, AdCallback callback);

    /**
     * Set ad position for windowed ads
     *
     * @param position Ad position (ABOVE_THE_FOLD, BELOW_THE_FOLD, HEADER, FOOTER,
     *                 SIDEBAR, UNKNOWN)
     */
    void setAdPosition(AdPosition position);

    /**
     * Get current ad position (manual override)
     *
     * @return Current ad position
     */
    AdPosition getCurrentAdPosition();

    /**
     * Get effective ad position (response position takes precedence)
     *
     * @return Effective ad position
     */
    AdPosition getEffectiveAdPosition();

    /**
     * Get response ad position
     *
     * @return Response ad position
     */
    AdPosition getResponseAdPosition();

    /**
     * Clean up SDK resources
     */
    void cleanup();

    /**
     * Check if SDK is initialized
     *
     * @return true if SDK is initialized, false otherwise
     */
    boolean isInitialized();

    /**
     * Direct SDK version string.
     */
    String getSdkVersion();

    /**
     * Request consent information update
     * This should be called before showing ads to ensure compliance
     *
     * @param callback Callback for consent information update events
     */
    void requestConsentInfoUpdate(ConsentCallback callback);

    /**
     * Show consent form to user
     * This should be called when consent is required
     *
     * @param callback Callback for consent form events
     */
    void showConsentForm(ConsentCallback callback);

    /**
     * True only when GDPR applicability is known to be 1 and explicit consent is not true.
     * Unknown applicability returns false. This is not an AAID permission.
     */
    boolean isConsentRequired();

    /**
     * True only for an explicit hasUserConsent=true that is not blocked by COPPA or do-not-sell.
     * A TC string, UMP canRequestAds(), and this flag do not by themselves authorize AAID.
     * Unknown returns false.
     */
    boolean hasAdsConsent();

    /**
     * Always false. This SDK has no separate analytics-consent source and does not copy advertising consent.
     */
    boolean hasAnalyticsConsent();

    /**
     * Get current consent status summary
     *
     * @return String representation of current consent status
     */
    String getConsentStatusSummary();

    /**
     * Reset consent information (for testing purposes)
     */
    void resetConsent();

    /**
     * Enable debug mode for consent testing
     *
     * @param deviceId Device ID for debug mode
     */
    void enableConsentDebugMode(String deviceId);
}
