package com.bidinfluence.sdk;

import android.content.Context;
import android.view.View;

import com.bidinfluence.sdk.config.SDKConfig;
import com.bidinfluence.sdk.httpProvider.HttpProvider;
import com.bidinfluence.sdk.interfaces.AdCallback;
import com.bidinfluence.sdk.interfaces.ConsentCallback;
import com.bidinfluence.sdk.interfaces.IBidinfluenceSDK;
import com.bidinfluence.sdk.models.enums.AdPosition;
import com.bidinfluence.sdk.utils.SDKLogger;

/**
 * Main entry point for Bidinfluence SDK
 * This class provides a simple static interface for external applications
 * to initialize and use the SDK
 */
public class BidinfluenceSDK {

    private static final String TAG = "BidinfluenceSDK";
    private static IBidinfluenceSDK sdkInstance;

    /**
     * Initialize the SDK with required parameters
     *
     * @param context Application context
     * @param config  SDK configuration object
     */
    /**
     * Test-app hook for the raw ad HTTP status and body. Pass null to stop receiving.
     */
    public static void setResponseObserver(HttpProvider.ResponseObserver observer) {
        HttpProvider.setResponseObserver(observer);
    }

    public static void initialize(Context context, SDKConfig config) {
        if (sdkInstance != null) {
            SDKLogger.w(TAG, "SDK already initialized");
            return;
        }

        try {
            sdkInstance = new BidinfluenceSDKImpl();
            sdkInstance.initialize(context, config);
            SDKLogger.d(TAG, "SDK initialized successfully");
        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to initialize SDK: " + e.getMessage(), e);
            throw new RuntimeException("SDK initialization failed", e);
        }
    }

    /**
     * Show image ad - display mode determined by response position
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     */
    public static void showImageAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.showImageAd(placementId, callback);
    }

    public static void loadImageAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.loadImageAd(placementId, callback);
    }

    public static void loadInterstitialAd(String placementId, boolean imageCreative, AdCallback callback) {
        checkInitialization();
        sdkInstance.loadInterstitialAd(placementId, imageCreative, callback);
    }

    public static void loadRewardedAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.loadRewardedAd(placementId, callback);
    }

    public static void setDisplayActivity(android.app.Activity activity) {
        if (sdkInstance != null) {
            sdkInstance.setDisplayActivity(activity);
        }
    }

    public static void setPrivacyOverrides(Boolean hasUserConsent, Boolean doNotSell, Boolean coppa) {
        if (sdkInstance != null) {
            sdkInstance.setPrivacyOverrides(hasUserConsent, doNotSell, coppa);
        }
    }

    public static String getSdkVersion() {
        return sdkInstance != null ? sdkInstance.getSdkVersion() : "1.0.0";
    }

    /**
     * Show video ad - display mode determined by response position
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     */
    public static void showVideoAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.showVideoAd(placementId, callback);
    }

    /**
     * Interstitial VAST (same as {@link #showVideoAd(String, AdCallback)}; no reward).
     */
    public static void showInterstitialVideoAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.showInterstitialVideoAd(placementId, callback);
    }

    /**
     * Rewarded VAST; reward only after full completion.
     */
    public static void showRewardedVideoAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.showRewardedVideoAd(placementId, callback);
    }

    /**
     * Debug-only: present inline VAST as rewarded through the same {@code AdDisplayManager}
     * dialog path as {@link #showRewardedVideoAd(String, AdCallback)}.
     * Requires {@link com.bidinfluence.sdk.config.SDKConfig.Builder#enableDebugMode(boolean)}.
     */
    public static void debugPresentRewardedVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            AdCallback callback) {
        checkInitialization();
        sdkInstance.debugPresentRewardedVast(activity, placementId, vastXml, callback);
    }

    /**
     * Debug-only: present inline VAST as interstitial through the production dialog path.
     */
    public static void debugPresentInterstitialVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            AdCallback callback) {
        checkInitialization();
        sdkInstance.debugPresentInterstitialVast(activity, placementId, vastXml, callback);
    }

    /**
     * Show skippable video ad - display mode determined by response position
     *
     * @param placementId       Ad placement ID
     * @param callback          Callback for ad events
     */
    @Deprecated
    public static void showSkippableVideoAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.showSkippableVideoAd(placementId, callback);
    }

    /**
     * Show native ad - display mode determined by response position
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     */
    public static void showNativeAd(String placementId, AdCallback callback) {
        checkInitialization();
        sdkInstance.showNativeAd(placementId, callback);
    }

    /**
     * Get image ad view for integration into layouts (no dialog)
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     * @return View that can be added to any layout
     */
    public static View getImageAdView(String placementId, AdCallback callback) {
        checkInitialization();
        return sdkInstance.getImageAdView(placementId, callback);
    }

    /**
     * Get video ad view for integration into layouts (no dialog)
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     * @return View that can be added to any layout
     */
    public static View getVideoAdView(String placementId, AdCallback callback) {
        checkInitialization();
        return sdkInstance.getVideoAdView(placementId, callback);
    }

    /**
     * Outstream / in-feed video ad view with viewability-based autoplay.
     */
    public static View getOutstreamVideoAdView(String placementId, AdCallback callback) {
        checkInitialization();
        return sdkInstance.getOutstreamVideoAdView(placementId, callback);
    }

    /**
     * Get native ad view for integration into layouts (no dialog)
     *
     * @param placementId Ad placement ID
     * @param callback    Callback for ad events
     * @return View that can be added to any layout
     */
    public static View getNativeAdView(String placementId, AdCallback callback) {
        checkInitialization();
        return sdkInstance.getNativeAdView(placementId, callback);
    }

    /**
     * Set ad position for windowed ads
     *
     * @param position Ad position (ABOVE_THE_FOLD, BELOW_THE_FOLD, HEADER, FOOTER,
     *                 SIDEBAR, UNKNOWN)
     */
    public static void setAdPosition(AdPosition position) {
        checkInitialization();
        sdkInstance.setAdPosition(position);
    }

    /**
     * QA / host override for video dialog mode (fullscreen vs windowed).
     * Default is {@link com.bidinfluence.sdk.video.VideoUiDefaults.FullscreenPolicy#AUTO}.
     */
    public static void setVideoFullscreenPolicy(com.bidinfluence.sdk.video.VideoUiDefaults.FullscreenPolicy policy) {
        com.bidinfluence.sdk.video.VideoUiDefaults.setFullscreenPolicy(policy);
    }

    public static com.bidinfluence.sdk.video.VideoUiDefaults.FullscreenPolicy getVideoFullscreenPolicy() {
        return com.bidinfluence.sdk.video.VideoUiDefaults.getFullscreenPolicy();
    }

    /**
     * Get current ad position (manual override)
     *
     * @return Current ad position
     */
    public static AdPosition getCurrentAdPosition() {
        checkInitialization();
        return sdkInstance.getCurrentAdPosition();
    }

    /**
     * Get effective ad position (response position takes precedence)
     *
     * @return Effective ad position
     */
    public static AdPosition getEffectiveAdPosition() {
        checkInitialization();
        return sdkInstance.getEffectiveAdPosition();
    }

    /**
     * Get response ad position
     *
     * @return Response ad position
     */
    public static AdPosition getResponseAdPosition() {
        checkInitialization();
        return sdkInstance.getResponseAdPosition();
    }

    /**
     * Clean up SDK resources
     */
    public static void cleanup() {
        if (sdkInstance != null) {
            sdkInstance.cleanup();
            sdkInstance = null;
        }
    }

    /**
     * Check if SDK is initialized
     *
     * @return true if SDK is initialized, false otherwise
     */
    public static boolean isInitialized() {
        return sdkInstance != null && sdkInstance.isInitialized();
    }

    /**
     * Request consent information update
     * This should be called before showing ads to ensure compliance
     *
     * @param callback Callback for consent information update events
     */
    public static void requestConsentInfoUpdate(ConsentCallback callback) {
        checkInitialization();
        sdkInstance.requestConsentInfoUpdate(callback);
    }

    /**
     * Show consent form to user
     * This should be called when consent is required
     *
     * @param callback Callback for consent form events
     */
    public static void showConsentForm(ConsentCallback callback) {
        checkInitialization();
        sdkInstance.showConsentForm(callback);
    }

    /**
     * Check if consent is required for the current user
     *
     * @return true if consent is required, false otherwise
     */
    public static boolean isConsentRequired() {
        checkInitialization();
        return sdkInstance.isConsentRequired();
    }

    /**
     * Check if user has given consent for ads
     *
     * @return true if user has consented to ads, false otherwise
     */
    public static boolean hasAdsConsent() {
        checkInitialization();
        return sdkInstance.hasAdsConsent();
    }

    /**
     * Check if user has given consent for analytics
     *
     * @return true if user has consented to analytics, false otherwise
     */
    public static boolean hasAnalyticsConsent() {
        checkInitialization();
        return sdkInstance.hasAnalyticsConsent();
    }

    /**
     * Get current consent status summary
     *
     * @return String representation of current consent status
     */
    public static String getConsentStatusSummary() {
        checkInitialization();
        return sdkInstance.getConsentStatusSummary();
    }

    /**
     * Reset consent information (for testing purposes)
     */
    public static void resetConsent() {
        checkInitialization();
        sdkInstance.resetConsent();
    }

    /**
     * Enable debug mode for consent testing
     *
     * @param deviceId Device ID for debug mode
     */
    public static void enableConsentDebugMode(String deviceId) {
        checkInitialization();
        sdkInstance.enableConsentDebugMode(deviceId);
    }

    private static void checkInitialization() {
        if (sdkInstance == null || !sdkInstance.isInitialized()) {
            throw new IllegalStateException("SDK not initialized. Call BidinfluenceSDK.initialize() first.");
        }
    }
}
