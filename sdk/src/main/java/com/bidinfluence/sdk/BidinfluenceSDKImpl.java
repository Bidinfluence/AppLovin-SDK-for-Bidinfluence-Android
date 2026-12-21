
package com.bidinfluence.sdk;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.TextView;

import com.bidinfluence.sdk.config.SDKConfig;
import com.bidinfluence.sdk.consent.ConsentManager;
import com.bidinfluence.sdk.device.providers.DeviceInfoProvider;
import com.bidinfluence.sdk.httpProvider.HttpProvider;
import com.bidinfluence.sdk.interfaces.AdCallback;
import com.bidinfluence.sdk.interfaces.ConsentCallback;
import com.bidinfluence.sdk.interfaces.IBidinfluenceSDK;
import com.bidinfluence.sdk.models.DeviceInfo;
import com.bidinfluence.sdk.models.enums.AdPosition;
import com.bidinfluence.sdk.ads.ImageAdType;
import com.bidinfluence.sdk.ads.NativeAdType;
import com.bidinfluence.sdk.ads.VideoAdFormat;
import com.bidinfluence.sdk.ads.VideoAdType;
import com.bidinfluence.sdk.openrtb.VideoPodConfig;
import com.bidinfluence.sdk.privacy.PrivacyResolver;
import com.bidinfluence.sdk.privacy.PrivacyState;
import com.bidinfluence.sdk.view.VideoAdPlayerFactory;
import com.bidinfluence.sdk.view.ImaSdkBootstrap;
import com.bidinfluence.sdk.utils.SDKLogger;

/**
 * Main implementation of Bidinfluence SDK
 * This class handles all ad operations and provides a clean interface for
 * external applications
 */
public class BidinfluenceSDKImpl implements IBidinfluenceSDK {

    private static final String TAG = "BidinfluenceSDKImpl";

    private static final int ERROR_VIDEO_ADS_DISABLED = -2;

    /** Video APIs used from the liteNoVideo artifact (no IMA / Media3 on classpath). */
    public static final int ERROR_VIDEO_UNSUPPORTED = -3;

    private static final String MSG_VIDEO_ADS_DISABLED =
            "Video ads are disabled in SDKConfig (videoAdsEnabled=false). "
                    + "Use SDKConfig.Builder.videoAdsEnabled(true) to enable VAST/IMA playback.";

    private static final String MSG_VIDEO_UNSUPPORTED =
            "Video ads are not supported in liteNoVideo artifact";

    private Context context;
    private SDKConfig config;
    private DeviceInfo deviceInfo;
    private AdDisplayManager adDisplayManager;
    private DeviceInfoProvider deviceInfoProvider;
    private ConsentManager consentManager;
    private boolean isInitialized = false;
    private volatile Activity pendingDisplayActivity;
    private volatile boolean pendingPrivacyOverrides;
    private volatile Boolean pendingHasUserConsent;
    private volatile Boolean pendingDoNotSell;
    private volatile Boolean pendingCoppa;

    @Override
    public void initialize(Context context, SDKConfig config) {
        if (isInitialized) {
            SDKLogger.w(TAG, "SDK already initialized");
            return;
        }

        this.context = context;
        this.config = config;
        ResumedActivityTracker.install(context);

        // Configure logging based on SDKConfig
        SDKLogger.setLoggingEnabled(config.isEnableLogging());
        SDKLogger.setDefaultTag(TAG);

        if (config.isVideoAdsEnabled()) {
            ImaSdkBootstrap.initialize(context);
        }

        try {

            deviceInfoProvider = new DeviceInfoProvider(context, config);
            consentManager = deviceInfoProvider.getConsentManager();
            deviceInfoProvider.setDeviceInfoListener(this::publishDeviceInfo);
            HttpProvider.setPrivacyStateSupplier(deviceInfoProvider::currentPrivacy);

            deviceInfoProvider.getDeviceInfoAsync(deviceInfo -> {
                this.deviceInfo = deviceInfo;

                this.adDisplayManager = new AdDisplayManager(
                        context,
                        deviceInfo,
                        config.getVideoPlayerProvider(),
                        config.isVideoAdsEnabled(),
                        config.isAutoClose(),
                        VideoPodConfig.fromSdkConfig(config));
                if (pendingDisplayActivity != null) {
                    this.adDisplayManager.setDisplayActivity(pendingDisplayActivity);
                }
                if (pendingPrivacyOverrides && deviceInfoProvider != null) {
                    deviceInfoProvider.setPrivacyOverrides(pendingHasUserConsent, pendingDoNotSell, pendingCoppa);
                }

                this.isInitialized = true;
                SDKLogger.d(TAG, "SDK initialized successfully");

                if (config.getDefaultAdPosition() != null) {
                    AdPosition position = AdPosition.fromString(config.getDefaultAdPosition());
                    setAdPosition(position);
                }
            });

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to initialize SDK: " + e.getMessage(), e);
            throw new RuntimeException("SDK initialization failed", e);
        }
    }

    @Override
    public void showImageAd(String placementId, AdCallback callback) {
        checkInitialization();
        if (callback != null)
            callback.onAdLoading(placementId);

        try {
            ImageAdType imageAdType = new ImageAdType(placementId);
            String url = imageAdType.buildRequestUrl(requestDeviceInfo()).toString();

            adDisplayManager.showImageAdWithResponsePosition(placementId, url, callback);

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to show image ad: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to show image ad: " + e.getMessage());
            }
        }
    }

    @Override
    public void showVideoAd(String placementId, AdCallback callback) {
        showInterstitialVideoAd(placementId, callback);
    }

    @Override
    public void showInterstitialVideoAd(String placementId, AdCallback callback) {
        showVideoInternal(placementId, callback, VideoAdFormat.INTERSTITIAL);
    }

    @Override
    public void showRewardedVideoAd(String placementId, AdCallback callback) {
        showVideoInternal(placementId, callback, VideoAdFormat.REWARDED);
    }

    @Override
    public void debugPresentRewardedVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            AdCallback callback) {
        debugPresentVast(activity, placementId, vastXml, VideoAdFormat.REWARDED, callback);
    }

    @Override
    public void debugPresentInterstitialVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            AdCallback callback) {
        debugPresentVast(activity, placementId, vastXml, VideoAdFormat.INTERSTITIAL, callback);
    }

    private void debugPresentVast(
            android.app.Activity activity,
            String placementId,
            String vastXml,
            VideoAdFormat format,
            AdCallback callback) {
        checkInitialization();
        if (callback == null) {
            return;
        }
        if (config == null || !config.isEnableDebugMode()) {
            callback.onAdFailed(placementId, -1, "debugPresentVast requires enableDebugMode(true)");
            return;
        }
        if (!config.isVideoAdsEnabled() || !VideoAdPlayerFactory.isVideoSupported()) {
            callback.onAdFailed(placementId, ERROR_VIDEO_UNSUPPORTED, MSG_VIDEO_UNSUPPORTED);
            return;
        }
        callback.onAdLoading(placementId);
        callback.onAdLoaded(placementId);
        adDisplayManager.presentInlineVastDebug(placementId, vastXml, format, callback, activity);
    }

    private void showVideoInternal(String placementId, AdCallback callback, VideoAdFormat format) {
        checkInitialization();
        if (callback == null) {
            return;
        }
        if (!config.isVideoAdsEnabled()) {
            SDKLogger.w(TAG, MSG_VIDEO_ADS_DISABLED);
            callback.onAdFailed(placementId, ERROR_VIDEO_ADS_DISABLED, MSG_VIDEO_ADS_DISABLED);
            return;
        }
        if (!VideoAdPlayerFactory.isVideoSupported()) {
            SDKLogger.w(TAG, MSG_VIDEO_UNSUPPORTED);
            callback.onAdFailed(placementId, ERROR_VIDEO_UNSUPPORTED, MSG_VIDEO_UNSUPPORTED);
            return;
        }
        callback.onAdLoading(placementId);

        try {
            VideoAdType videoAdType = new VideoAdType(placementId);
            String url = videoAdType.buildRequestUrl(requestDeviceInfo()).toString();

            adDisplayManager.showVideoAdWithResponsePosition(placementId, url, format, callback);

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to show video ad: " + e.getMessage(), e);
            callback.onAdFailed(placementId, -1, "Failed to show video ad: " + e.getMessage());
        }
    }

    @Override
    public void showSkippableVideoAd(String placementId, AdCallback callback) {
        checkInitialization();
        if (!config.isVideoAdsEnabled()) {
            SDKLogger.w(TAG, MSG_VIDEO_ADS_DISABLED);
            if (callback != null) {
                callback.onAdFailed(placementId, ERROR_VIDEO_ADS_DISABLED, MSG_VIDEO_ADS_DISABLED);
            }
            return;
        }
        if (callback != null) {
            callback.onAdLoading(placementId);
        }

        try {

            AdPosition effectivePosition = adDisplayManager.getEffectiveAdPosition();
            boolean shouldShowFullScreen = shouldShowFullScreen(effectivePosition);

            if (shouldShowFullScreen) {
                adDisplayManager.showSkippableVideoAdFullScreen(placementId);
            } else {
                adDisplayManager.showSkippableVideoAdFullScreen(placementId);
                //adDisplayManager.showSkippableVideoAdWindowed(installButtonText);
            }

            // Test / file-based flow: callbacks are not wired to IMA lifecycle here.

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to show skippable video ad: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to show skippable video ad: " + e.getMessage());
            }
        }
    }

    @Override
    public void showNativeAd(String placementId, AdCallback callback) {
        checkInitialization();
        if (callback != null)
            callback.onAdLoading(placementId);

        try {
            NativeAdType nativeAdType = new NativeAdType(placementId);
            String url = nativeAdType.buildRequestUrl(requestDeviceInfo()).toString();

            // Determine display mode based on response position
            AdPosition effectivePosition = adDisplayManager.getEffectiveAdPosition();
            boolean shouldShowFullScreen = shouldShowFullScreen(effectivePosition);

            if (shouldShowFullScreen) {
                adDisplayManager.showAdNativeFullScreenFromUrl(placementId, url, callback);
            } else {
                adDisplayManager.showAdNativeWindowedFromUrl(placementId, url, callback);
            }

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to show native ad: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to show native ad: " + e.getMessage());
            }
        }
    }

    /**
     * Determine if ad should be shown in full screen based on position
     *
     * @param position Ad position from response
     * @return true if should show full screen, false for windowed
     */
    private boolean shouldShowFullScreen(AdPosition position) {
        switch (position) {
            case FULL_SCREEN:
                return true;
            case UNKNOWN:
            case ABOVE_THE_FOLD:
            case BELOW_THE_FOLD:
            case HEADER:
            case FOOTER:
            case SIDEBAR:
            case MAYBE_DEPENDING_ON_SCREEN_SIZE:
            default:
                return false;
        }
    }

    @Override
    public View getImageAdView(String placementId, AdCallback callback) {
        checkInitialization();
        if (callback != null)
            callback.onAdLoading(placementId);

        try {
            ImageAdType imageAdType = new ImageAdType(placementId);
            String url = imageAdType.buildRequestUrl(requestDeviceInfo()).toString();

            return adDisplayManager.getImageAdView(placementId, url, callback);

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to get image ad view: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to get image ad view: " + e.getMessage());
            }
            return createErrorView("Failed to load image ad: " + e.getMessage());
        }
    }

    @Override
    public View getVideoAdView(String placementId, AdCallback callback) {
        checkInitialization();
        if (!config.isVideoAdsEnabled()) {
            SDKLogger.w(TAG, MSG_VIDEO_ADS_DISABLED);
            if (callback != null) {
                callback.onAdFailed(placementId, ERROR_VIDEO_ADS_DISABLED, MSG_VIDEO_ADS_DISABLED);
            }
            return createErrorView(MSG_VIDEO_ADS_DISABLED);
        }
        if (!VideoAdPlayerFactory.isVideoSupported()) {
            if (callback != null) {
                callback.onAdFailed(placementId, ERROR_VIDEO_UNSUPPORTED, MSG_VIDEO_UNSUPPORTED);
            }
            return createErrorView(MSG_VIDEO_UNSUPPORTED);
        }
        if (callback != null) {
            callback.onAdLoading(placementId);
        }

        try {
            VideoAdType videoAdType = new VideoAdType(placementId);
            String url = videoAdType.buildRequestUrl(requestDeviceInfo()).toString();

            return adDisplayManager.getVideoAdView(placementId, url, VideoAdFormat.INTERSTITIAL, callback);

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to get video ad view: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to get video ad view: " + e.getMessage());
            }
            return createErrorView("Failed to load video ad: " + e.getMessage());
        }
    }

    @Override
    public View getOutstreamVideoAdView(String placementId, AdCallback callback) {
        checkInitialization();
        if (!config.isVideoAdsEnabled()) {
            if (callback != null) {
                callback.onAdFailed(placementId, ERROR_VIDEO_ADS_DISABLED, MSG_VIDEO_ADS_DISABLED);
            }
            return createErrorView(MSG_VIDEO_ADS_DISABLED);
        }
        if (!VideoAdPlayerFactory.isVideoSupported()) {
            if (callback != null) {
                callback.onAdFailed(placementId, ERROR_VIDEO_UNSUPPORTED, MSG_VIDEO_UNSUPPORTED);
            }
            return createErrorView(MSG_VIDEO_UNSUPPORTED);
        }
        if (callback != null) {
            callback.onAdLoading(placementId);
        }
        try {
            VideoAdType videoAdType = new VideoAdType(placementId);
            String url = videoAdType.buildRequestUrl(requestDeviceInfo()).toString();
            return adDisplayManager.getOutstreamVideoAdView(placementId, url, callback);
        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to get outstream video ad view: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to get outstream video ad view: " + e.getMessage());
            }
            return createErrorView("Failed to load outstream video ad: " + e.getMessage());
        }
    }

    @Override
    public View getNativeAdView(String placementId, AdCallback callback) {
        checkInitialization();
        if (callback != null)
            callback.onAdLoading(placementId);

        try {
            NativeAdType nativeAdType = new NativeAdType(placementId);
            String url = nativeAdType.buildRequestUrl(requestDeviceInfo()).toString();

            return adDisplayManager.getNativeAdView(placementId, url, callback);

        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to get native ad view: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to get native ad view: " + e.getMessage());
            }
            return createErrorView("Failed to load native ad: " + e.getMessage());
        }
    }

    @Override
    public void setAdPosition(AdPosition position) {
        checkInitialization();
        if (adDisplayManager != null) {
            adDisplayManager.setAdPosition(position);
            SDKLogger.d(TAG, "Ad position set to: " + position.getDisplayName());
        }
    }

    @Override
    public AdPosition getCurrentAdPosition() {
        checkInitialization();
        if (adDisplayManager != null) {
            return adDisplayManager.getCurrentAdPosition();
        }
        return AdPosition.UNKNOWN;
    }

    @Override
    public AdPosition getEffectiveAdPosition() {
        if (adDisplayManager != null) {
            return adDisplayManager.getEffectiveAdPosition();
        }
        return AdPosition.UNKNOWN;
    }

    @Override
    public AdPosition getResponseAdPosition() {
        if (adDisplayManager != null) {
            return adDisplayManager.getResponseAdPosition();
        }
        return AdPosition.UNKNOWN;
    }

    @Override
    public void cleanup() {
        if (adDisplayManager != null) {
            adDisplayManager.cleanup();
        }
        if (deviceInfoProvider != null) {
            deviceInfoProvider.unregister();
        }
        HttpProvider.setPrivacyStateSupplier(null);
        isInitialized = false;
        SDKLogger.d(TAG, "SDK cleaned up");
    }

    @Override
    public boolean isInitialized() {
        return isInitialized;
    }

    @Override
    public String getSdkVersion() {
        return "1.0.0";
    }

    @Override
    public void setDisplayActivity(Activity activity) {
        pendingDisplayActivity = activity;
        if (adDisplayManager != null) {
            adDisplayManager.setDisplayActivity(activity);
        }
    }

    @Override
    public void setPrivacyOverrides(Boolean hasUserConsent, Boolean doNotSell, Boolean coppa) {
        pendingPrivacyOverrides = true;
        pendingHasUserConsent = hasUserConsent;
        pendingDoNotSell = doNotSell;
        pendingCoppa = coppa;
        if (deviceInfoProvider != null) {
            deviceInfoProvider.setPrivacyOverrides(hasUserConsent, doNotSell, coppa);
        }
    }

    @Override
    public void loadImageAd(String placementId, AdCallback callback) {
        checkInitialization();
        if (callback != null) {
            callback.onAdLoading(placementId);
        }
        try {
            ImageAdType imageAdType = new ImageAdType(placementId);
            String url = imageAdType.buildRequestUrl(requestDeviceInfo()).toString();
            adDisplayManager.preloadImageAd(placementId, url, callback);
        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to load image ad: " + e.getMessage(), e);
            if (callback != null) {
                callback.onAdFailed(placementId, -1, "Failed to load image ad: " + e.getMessage());
            }
        }
    }

    @Override
    public void loadInterstitialAd(String placementId, boolean imageCreative, AdCallback callback) {
        if (imageCreative) {
            loadImageAd(placementId, callback);
            return;
        }
        loadVideoAd(placementId, callback, VideoAdFormat.INTERSTITIAL);
    }

    @Override
    public void loadRewardedAd(String placementId, AdCallback callback) {
        loadVideoAd(placementId, callback, VideoAdFormat.REWARDED);
    }

    private void loadVideoAd(String placementId, AdCallback callback, VideoAdFormat format) {
        checkInitialization();
        if (callback == null) {
            return;
        }
        if (!config.isVideoAdsEnabled()) {
            callback.onAdFailed(placementId, ERROR_VIDEO_ADS_DISABLED, MSG_VIDEO_ADS_DISABLED);
            return;
        }
        if (!VideoAdPlayerFactory.isVideoSupported()) {
            callback.onAdFailed(placementId, ERROR_VIDEO_UNSUPPORTED, MSG_VIDEO_UNSUPPORTED);
            return;
        }
        callback.onAdLoading(placementId);
        try {
            VideoAdType videoAdType = new VideoAdType(placementId);
            String url = videoAdType.buildRequestUrl(requestDeviceInfo()).toString();
            adDisplayManager.preloadVideoAd(placementId, url, format, callback);
        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to load video ad: " + e.getMessage(), e);
            callback.onAdFailed(placementId, -1, "Failed to load video ad: " + e.getMessage());
        }
    }

    @Override
    public void requestConsentInfoUpdate(ConsentCallback callback) {
        checkInitialization();
        Activity consentActivity = resolveConsentActivity();
        if (consentActivity != null) {
            consentManager.requestConsentInfoUpdate(
                    consentActivity,
                    () -> deviceInfoProvider.getDeviceInfoWithCurrentConsent(newDeviceInfo -> {
                        publishDeviceInfo(newDeviceInfo);
                        if (callback != null) {
                            callback.onConsentInfoUpdated();
                        }
                    }));
        } else {
            SDKLogger.e(TAG, "Context is not an Activity, cannot request consent info update");
            if (callback != null) {
                callback.onConsentInfoUpdateFailed(new Exception("Context is not an Activity"));
            }
        }
    }

    @Override
    public void showConsentForm(ConsentCallback callback) {
        checkInitialization();
        Activity consentActivity = resolveConsentActivity();
        if (consentActivity != null) {
            consentManager.loadAndShowConsentForm(
                    consentActivity,
                    formError -> {
                        SDKLogger.e(TAG, "Consent form error");
                        if (callback != null) {
                            callback.onConsentFormError(new Exception(formError.getMessage()));
                        }
                    },
                    () -> deviceInfoProvider.getDeviceInfoWithCurrentConsent(this::publishDeviceInfo));
        } else {
            SDKLogger.e(TAG, "Context is not an Activity, cannot show consent form");
            if (callback != null) {
                callback.onConsentFormError(new Exception("Context is not an Activity"));
            }
        }
    }

    @Override
    public boolean isConsentRequired() {
        checkInitialization();
        PrivacyState state = PrivacyResolver.resolve(config, consentManager.currentSnapshot());
        return state.gdpr != null && state.gdpr == 1 && !Boolean.TRUE.equals(state.hasUserConsent);
    }

    @Override
    public boolean hasAdsConsent() {
        checkInitialization();
        PrivacyState state = PrivacyResolver.resolve(config, consentManager.currentSnapshot());
        return Boolean.TRUE.equals(state.hasUserConsent)
                && !Boolean.TRUE.equals(state.coppa)
                && !Boolean.TRUE.equals(state.doNotSell);
    }

    @Override
    public boolean hasAnalyticsConsent() {
        checkInitialization();
        return false;
    }

    @Override
    public String getConsentStatusSummary() {
        checkInitialization();
        return consentManager.getConsentSummary();
    }

    @Override
    public void resetConsent() {
        checkInitialization();
        consentManager.resetConsent();
        SDKLogger.d(TAG, "Consent information reset");
    }

    @Override
    public void enableConsentDebugMode(String deviceId) {
        checkInitialization();
        consentManager.setDebugConsentGeography(true);
        SDKLogger.d(TAG, "Consent debug geography enabled; device id present=" + (deviceId != null && !deviceId.isEmpty()));
    }

    /**
     * Set mock consent data for testing purposes
     * This is useful for testing Polish region scenarios
     */
    public void setMockConsentData(boolean gdprApplies, String gdprConsent, String additionalConsent, String gppString,
                                   String usPrivacy) {
        checkInitialization();
        consentManager.setMockConsentData(gdprApplies, gdprConsent, additionalConsent, gppString, usPrivacy);
    }

    /**
     * Set Polish region test consent data
     */
    public void setPolishTestConsentData(String testCase) {
        checkInitialization();
        consentManager.setPolishTestConsentData(testCase);
    }

    private Activity resolveConsentActivity() {
        if (pendingDisplayActivity != null && !pendingDisplayActivity.isFinishing()) {
            return pendingDisplayActivity;
        }
        Activity resumed = ResumedActivityTracker.get();
        if (resumed != null) {
            return resumed;
        }
        if (context instanceof Activity) {
            return (Activity) context;
        }
        return null;
    }

    private void checkInitialization() {
        if (!isInitialized) {
            throw new IllegalStateException("SDK not initialized. Call initialize() first.");
        }
    }

    private View createErrorView(String errorMessage) {
        TextView errorView = new TextView(context);
        errorView.setText(errorMessage);
        errorView.setTextColor(0xFFFF0000);
        errorView.setPadding(16, 16, 16, 16);
        errorView.setBackgroundColor(0xFFFFE0E0);
        return errorView;
    }

    public SDKConfig getConfig() {
        return config;
    }

    public void setConfig(SDKConfig config) {
        this.config = config;
        if (config != null) {
            SDKLogger.setLoggingEnabled(config.isEnableLogging());
        }
        if (deviceInfoProvider != null) {
            deviceInfoProvider.updateConfig(config);
            publishDeviceInfo(deviceInfoProvider.snapshotForRequest());
            deviceInfoProvider.getDeviceInfoAsync(this::publishDeviceInfo);
        }
    }

    private DeviceInfo requestDeviceInfo() {
        if (deviceInfoProvider == null) {
            return deviceInfo;
        }
        DeviceInfo fresh = deviceInfoProvider.snapshotForRequest();
        publishDeviceInfo(fresh);
        return fresh;
    }

    private void publishDeviceInfo(DeviceInfo fresh) {
        if (fresh == null) {
            return;
        }
        this.deviceInfo = fresh;
        if (adDisplayManager != null) {
            adDisplayManager.setDeviceInfo(fresh);
        }
    }
}
