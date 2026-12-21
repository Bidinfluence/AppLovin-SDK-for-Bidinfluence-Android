package com.applovin.mediation.adapters;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.annotation.Nullable;

import com.applovin.mediation.MaxAdFormat;
import com.applovin.mediation.adapter.MaxAdapter;
import com.applovin.mediation.adapter.MaxAdapterError;
import com.applovin.mediation.adapter.MaxAdViewAdapter;
import com.applovin.mediation.adapter.MaxInterstitialAdapter;
import com.applovin.mediation.adapter.MaxRewardedAdapter;
import com.applovin.mediation.adapter.MaxSignalProvider;
import com.applovin.mediation.adapter.listeners.MaxAdViewAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxInterstitialAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxRewardedAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxSignalCollectionListener;
import com.applovin.mediation.adapter.parameters.MaxAdapterInitializationParameters;
import com.applovin.mediation.adapter.parameters.MaxAdapterParameters;
import com.applovin.mediation.adapter.parameters.MaxAdapterResponseParameters;
import com.applovin.mediation.adapter.parameters.MaxAdapterSignalCollectionParameters;
import com.applovin.mediation.adapters.bidinfluence.BuildConfig;
import com.applovin.sdk.AppLovinSdk;
import com.bidinfluence.sdk.BidinfluenceSDK;
import com.bidinfluence.sdk.config.SDKConfig;
import com.bidinfluence.sdk.interfaces.AdCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bidinfluence MAX Mediation Adapter.
 * Integrates the direct Bidinfluence Android SDK with AppLovin MAX for Banner,
 * Interstitial, and Rewarded ads.
 * <p>
 * Native MAX is not supported in this release.
 * Built against AppLovin SDK 13.0.x ({@code com.applovin.mediation.adapter} package layout).
 */
public class BidinfluenceMediationAdapter
        extends MediationAdapterBase
        implements MaxAdViewAdapter, MaxInterstitialAdapter, MaxRewardedAdapter, MaxSignalProvider {

    private static final long INIT_TIMEOUT_MS = 15_000L;
    private static final long INIT_POLL_MS = 50L;

    private static final Object INIT_LOCK = new Object();
    private static final List<MaxAdapter.OnCompletionListener> pendingInitListeners = new ArrayList<>();
    private static final AtomicBoolean sdkInitStarted = new AtomicBoolean(false);
    private static final AtomicBoolean sdkInitComplete = new AtomicBoolean(false);
    private static volatile MaxAdapter.InitializationStatus status = MaxAdapter.InitializationStatus.INITIALIZING;
    private static volatile String lastInitError;

    private volatile View cachedAdView;
    private volatile String cachedInterstitialPlacementId;
    private volatile boolean cachedInterstitialIsImage;
    private volatile String cachedRewardedPlacementId;

    public BidinfluenceMediationAdapter(final AppLovinSdk sdk) {
        super(sdk);
    }

    @Override
    public String getSdkVersion() {
        try {
            if (BidinfluenceSDK.isInitialized()) {
                return BidinfluenceSDK.getSdkVersion();
            }
        } catch (Throwable ignored) {
        }
        return BuildConfig.SDK_VERSION_NAME;
    }

    @Override
    public String getAdapterVersion() {
        return BuildConfig.VERSION_NAME;
    }

    @Override
    public void onDestroy() {
        cachedAdView = null;
        cachedInterstitialPlacementId = null;
        cachedInterstitialIsImage = false;
        cachedRewardedPlacementId = null;
    }

    @Override
    public void collectSignal(final MaxAdapterSignalCollectionParameters parameters, @Nullable final Activity activity,
            final MaxSignalCollectionListener callback) {
        try {
            bindSession(activity, parameters);
            final String signal = "{\"network\":\"bidinfluence\""
                    + ",\"sdk_version\":\"" + getSdkVersion() + "\""
                    + ",\"adapter_version\":\"" + getAdapterVersion() + "\""
                    + ",\"video_ads_enabled\":" + BuildConfig.VIDEO_ADS_ENABLED
                    + "}";
            callback.onSignalCollected(signal);
        } catch (Exception e) {
            log("Bidinfluence signal collection failed: " + e.getMessage());
            callback.onSignalCollectionFailed(e.getMessage() != null ? e.getMessage() : "Signal collection failed");
        }
    }

    @Override
    public void initialize(final MaxAdapterInitializationParameters parameters, @Nullable final Activity activity,
            final MaxAdapter.OnCompletionListener onCompletionListener) {
        bindSession(activity, parameters);

        if (sdkInitComplete.get()) {
            onCompletionListener.onCompletion(status, status == MaxAdapter.InitializationStatus.INITIALIZED_SUCCESS
                    ? null
                    : lastInitError);
            return;
        }

        synchronized (INIT_LOCK) {
            pendingInitListeners.add(onCompletionListener);

            if (sdkInitComplete.get()) {
                completePendingInitializations();
                return;
            }

            if (sdkInitStarted.get()) {
                return;
            }
            sdkInitStarted.set(true);
        }

        final String appId = parameters.getServerParameters().getString("app_id");
        final boolean hasAppId = appId != null && !appId.isEmpty();
        if (hasAppId) {
            log("Initializing Bidinfluence SDK with app id: " + appId + "...");
        } else {
            log("MAX server parameter app_id is empty. Continuing initialization with the Android package name.");
        }

        Context applicationContext = activity != null ? activity.getApplicationContext() : getApplicationContext();
        Context initContext = activity != null ? activity : applicationContext;
        if (initContext == null) {
            failInitialization("No context available");
            return;
        }

        try {
            boolean verboseLogging = false;
            try {
                verboseLogging = getWrappingSdk() != null
                        && getWrappingSdk().getSettings() != null
                        && getWrappingSdk().getSettings().isVerboseLoggingEnabled();
            } catch (Throwable ignored) {
            }

            SDKConfig.Builder configBuilder = new SDKConfig.Builder(initContext)
                    .enableLogging(verboseLogging)
                    .enableDebugMode(false)
                    .defaultAdTimeout(30000)
                    .defaultAdPosition("UNKNOWN")
                    .videoAdsEnabled(BuildConfig.VIDEO_ADS_ENABLED);
            if (hasAppId) {
                configBuilder.appId(appId);
            }
            String userId = parameters.getServerParameters().getString("user_id");
            if (userId == null || userId.isEmpty()) {
                userId = parameters.getServerParameters().getString("userId");
            }
            if (userId != null && !userId.isEmpty()) {
                configBuilder.userId(userId);
            }
            boolean autoClose = BidinfluenceServerParameters.readAutoClose(parameters.getServerParameters());
            configBuilder.autoClose(autoClose);
            applyPrivacyToConfig(configBuilder, parameters);

            String requestAuthority = parameters.getServerParameters().getString("request_authority");
            if (requestAuthority == null || requestAuthority.isEmpty()) {
                requestAuthority = parameters.getServerParameters().getString("ssp_host");
            }
            if (requestAuthority != null && !requestAuthority.isEmpty()) {
                log("Bidinfluence SDK 1.0.0 uses the built-in SSP host. Ignoring request_authority/ssp_host.");
            }

            SDKConfig config = configBuilder.build();
            if (!BidinfluenceSDK.isInitialized()) {
                BidinfluenceSDK.initialize(initContext, config);
            }
            bindSession(activity, parameters);
            waitForSdkInitialization(hasAppId, appId, activity, parameters);
        } catch (Exception e) {
            failInitialization(e.getMessage() != null ? e.getMessage() : "SDK initialization failed");
        }
    }

    private void waitForSdkInitialization(final boolean hasAppId, final String appId,
            @Nullable final Activity activity, final MaxAdapterInitializationParameters parameters) {
        final Handler handler = new Handler(Looper.getMainLooper());
        final long startedAt = System.currentTimeMillis();
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (BidinfluenceSDK.isInitialized()) {
                    log(hasAppId
                            ? "Bidinfluence SDK successfully initialized with app id: " + appId
                            : "Bidinfluence SDK successfully initialized without MAX app_id");
                    bindSession(activity, parameters);
                    sdkInitComplete.set(true);
                    status = MaxAdapter.InitializationStatus.INITIALIZED_SUCCESS;
                    lastInitError = null;
                    completePendingInitializations();
                    return;
                }
                if (System.currentTimeMillis() - startedAt >= INIT_TIMEOUT_MS) {
                    failInitialization("Bidinfluence SDK initialization timed out");
                    return;
                }
                handler.postDelayed(this, INIT_POLL_MS);
            }
        });
    }

    private static void failInitialization(final String message) {
        status = MaxAdapter.InitializationStatus.INITIALIZED_FAILURE;
        lastInitError = message;
        sdkInitComplete.set(true);
        completePendingInitializations();
    }

    private static void completePendingInitializations() {
        final List<MaxAdapter.OnCompletionListener> listeners;
        synchronized (INIT_LOCK) {
            listeners = new ArrayList<>(pendingInitListeners);
            pendingInitListeners.clear();
        }
        final String error = status == MaxAdapter.InitializationStatus.INITIALIZED_SUCCESS ? null : lastInitError;
        for (MaxAdapter.OnCompletionListener listener : listeners) {
            listener.onCompletion(status, error);
        }
    }

    private boolean isSdkReady() {
        return status == MaxAdapter.InitializationStatus.INITIALIZED_SUCCESS && BidinfluenceSDK.isInitialized();
    }

    private void bindSession(@Nullable final Activity activity, @Nullable final MaxAdapterParameters parameters) {
        if (activity != null) {
            BidinfluenceSDK.setDisplayActivity(activity);
        }
        if (parameters != null && BidinfluenceSDK.isInitialized()) {
            BidinfluenceSDK.setPrivacyOverrides(
                    parameters.hasUserConsent(),
                    parameters.isDoNotSell(),
                    parameters.isAgeRestrictedUser());
        }
    }

    private static void applyPrivacyToConfig(final SDKConfig.Builder configBuilder,
            final MaxAdapterParameters parameters) {
        if (parameters == null) {
            return;
        }
        Boolean hasUserConsent = parameters.hasUserConsent();
        if (hasUserConsent != null) {
            configBuilder.hasUserConsent(hasUserConsent);
        }
        Boolean doNotSell = parameters.isDoNotSell();
        if (doNotSell != null) {
            configBuilder.doNotSell(doNotSell);
        }
        Boolean ageRestricted = parameters.isAgeRestrictedUser();
        if (ageRestricted != null) {
            configBuilder.coppa(ageRestricted);
        }
        String consentString = parameters.getConsentString();
        if (consentString != null && !consentString.isEmpty()) {
            configBuilder.gdprConsent(consentString);
        }
    }

    private static boolean isStaticImageInterstitial(final MaxAdapterResponseParameters parameters) {
        final String[] keys = {"creative_type", "ad_format", "format", "bidinfluence_creative_type"};
        for (final String key : keys) {
            final String value = parameters.getServerParameters().getString(key);
            if (value == null || value.isEmpty()) {
                continue;
            }
            final String normalized = value.trim().toLowerCase();
            if ("image".equals(normalized) || "static".equals(normalized) || "banner".equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static MaxAdapterError videoUnsupportedError() {
        return new MaxAdapterError(
                MaxAdapterError.INVALID_CONFIGURATION.getCode(),
                "Video ads require the full-video Bidinfluence adapter and SDK.");
    }

    private static MaxAdapterError toLoadError(final int errorCode, final String errorMessage) {
        final String message = errorMessage != null ? errorMessage : "Ad load failed";
        if (errorCode == -2 || errorCode == -3) {
            return new MaxAdapterError(MaxAdapterError.INVALID_CONFIGURATION.getCode(), message);
        }
        return new MaxAdapterError(MaxAdapterError.NO_FILL.getCode(), message);
    }

    @Override
    public void loadAdViewAd(final MaxAdapterResponseParameters parameters, final MaxAdFormat adFormat,
            @Nullable final Activity activity, final MaxAdViewAdapterListener listener) {
        final String placementId = parameters.getThirdPartyAdPlacementId();
        log("Loading " + adFormat.getLabel() + " ad for placement: " + placementId + "...");

        if (!isSdkReady()) {
            log("Bidinfluence SDK not successfully initialized: failing " + adFormat.getLabel() + " ad load...");
            listener.onAdViewAdLoadFailed(MaxAdapterError.NOT_INITIALIZED);
            return;
        }

        bindSession(activity, parameters);
        final String pid = placementId != null ? placementId : "";
        try {
            final View[] adViewHolder = new View[1];
            final AtomicBoolean loadCompleted = new AtomicBoolean(false);
            adViewHolder[0] = BidinfluenceSDK.getImageAdView(pid, new AdCallback() {
                @Override
                public void onAdLoading(String placementId) {
                }

                @Override
                public void onAdLoaded(String placementId) {
                    if (!loadCompleted.compareAndSet(false, true)) {
                        return;
                    }
                    log("Bidinfluence " + adFormat.getLabel() + " ad loaded successfully");
                    cachedAdView = adViewHolder[0];
                    listener.onAdViewAdLoaded(adViewHolder[0]);
                }

                @Override
                public void onAdDisplayed(String placementId) {
                    listener.onAdViewAdDisplayed();
                }

                @Override
                public void onAdClicked(String placementId) {
                    listener.onAdViewAdClicked();
                }

                @Override
                public void onAdClosed(String placementId) {
                }

                @Override
                public void onAdFailed(String placementId, int errorCode, String errorMessage) {
                    if (!loadCompleted.compareAndSet(false, true)) {
                        return;
                    }
                    log("Bidinfluence " + adFormat.getLabel() + " ad load failed: " + errorMessage);
                    listener.onAdViewAdLoadFailed(toLoadError(errorCode, errorMessage));
                }
            });
            if (adViewHolder[0] == null && loadCompleted.compareAndSet(false, true)) {
                listener.onAdViewAdLoadFailed(MaxAdapterError.UNSPECIFIED);
            }
        } catch (Exception e) {
            log("Bidinfluence " + adFormat.getLabel() + " ad load error: " + e.getMessage());
            listener.onAdViewAdLoadFailed(new MaxAdapterError(MaxAdapterError.UNSPECIFIED.getCode(), e.getMessage()));
        }
    }

    @Override
    public void loadInterstitialAd(final MaxAdapterResponseParameters parameters, @Nullable final Activity activity,
            final MaxInterstitialAdapterListener listener) {
        final String placementId = parameters.getThirdPartyAdPlacementId();
        final String pid = placementId != null ? placementId : "";
        final boolean staticImage = isStaticImageInterstitial(parameters);
        log("Loading interstitial ad for placement: " + pid + "...");

        if (!isSdkReady()) {
            listener.onInterstitialAdLoadFailed(MaxAdapterError.NOT_INITIALIZED);
            return;
        }
        if (pid.isEmpty()) {
            listener.onInterstitialAdLoadFailed(MaxAdapterError.INVALID_CONFIGURATION);
            return;
        }
        if (!staticImage && !BuildConfig.VIDEO_ADS_ENABLED) {
            listener.onInterstitialAdLoadFailed(videoUnsupportedError());
            return;
        }

        bindSession(activity, parameters);
        BidinfluenceSDK.loadInterstitialAd(pid, staticImage, new AdCallback() {
            @Override
            public void onAdLoading(String placementId) {
            }

            @Override
            public void onAdLoaded(String placementId) {
                cachedInterstitialPlacementId = pid;
                cachedInterstitialIsImage = staticImage;
                listener.onInterstitialAdLoaded();
            }

            @Override
            public void onAdDisplayed(String placementId) {
            }

            @Override
            public void onAdClicked(String placementId) {
            }

            @Override
            public void onAdClosed(String placementId) {
            }

            @Override
            public void onAdFailed(String placementId, int errorCode, String errorMessage) {
                cachedInterstitialPlacementId = null;
                listener.onInterstitialAdLoadFailed(toLoadError(errorCode, errorMessage));
            }
        });
    }

    @Override
    public void showInterstitialAd(final MaxAdapterResponseParameters parameters, @Nullable final Activity activity,
            final MaxInterstitialAdapterListener listener) {
        final String placementId = parameters.getThirdPartyAdPlacementId();
        final String pid = placementId != null ? placementId : "";
        final boolean staticImage = isStaticImageInterstitial(parameters);
        log("Showing Bidinfluence interstitial ad for placement: " + pid + "...");

        if (!isSdkReady()) {
            listener.onInterstitialAdDisplayFailed(MaxAdapterError.NOT_INITIALIZED);
            return;
        }

        if (cachedInterstitialPlacementId == null || !cachedInterstitialPlacementId.equals(pid)) {
            listener.onInterstitialAdDisplayFailed(MaxAdapterError.INVALID_LOAD_STATE);
            return;
        }

        bindSession(activity, parameters);
        final AtomicBoolean displayed = new AtomicBoolean(false);
        final AdCallback callback = new AdCallback() {
            @Override
            public void onAdLoading(String placementId) {
            }

            @Override
            public void onAdLoaded(String placementId) {
            }

            @Override
            public void onAdDisplayed(String placementId) {
                if (displayed.compareAndSet(false, true)) {
                    listener.onInterstitialAdDisplayed();
                }
            }

            @Override
            public void onAdClicked(String placementId) {
                listener.onInterstitialAdClicked();
            }

            @Override
            public void onAdClosed(String placementId) {
                cachedInterstitialPlacementId = null;
                listener.onInterstitialAdHidden();
            }

            @Override
            public void onUserRewarded(String placementId) {
            }

            @Override
            public void onAdFailed(String placementId, int errorCode, String errorMessage) {
                cachedInterstitialPlacementId = null;
                listener.onInterstitialAdDisplayFailed(new MaxAdapterError(
                        MaxAdapterError.AD_DISPLAY_FAILED.getCode(),
                        errorMessage != null ? errorMessage : "Interstitial display failed"));
            }
        };

        if (cachedInterstitialIsImage || staticImage) {
            BidinfluenceSDK.showImageAd(pid, callback);
        } else {
            BidinfluenceSDK.showInterstitialVideoAd(pid, callback);
        }
    }

    @Override
    public void loadRewardedAd(final MaxAdapterResponseParameters parameters, @Nullable final Activity activity,
            final MaxRewardedAdapterListener listener) {
        final String placementId = parameters.getThirdPartyAdPlacementId();
        final String pid = placementId != null ? placementId : "";
        log("Loading rewarded ad for placement: " + pid + "...");

        if (!isSdkReady()) {
            listener.onRewardedAdLoadFailed(MaxAdapterError.NOT_INITIALIZED);
            return;
        }
        if (pid.isEmpty()) {
            listener.onRewardedAdLoadFailed(MaxAdapterError.INVALID_CONFIGURATION);
            return;
        }
        if (!BuildConfig.VIDEO_ADS_ENABLED) {
            listener.onRewardedAdLoadFailed(videoUnsupportedError());
            return;
        }

        bindSession(activity, parameters);
        BidinfluenceSDK.loadRewardedAd(pid, new AdCallback() {
            @Override
            public void onAdLoading(String placementId) {
            }

            @Override
            public void onAdLoaded(String placementId) {
                cachedRewardedPlacementId = pid;
                listener.onRewardedAdLoaded();
            }

            @Override
            public void onAdDisplayed(String placementId) {
            }

            @Override
            public void onAdClicked(String placementId) {
            }

            @Override
            public void onAdClosed(String placementId) {
            }

            @Override
            public void onAdFailed(String placementId, int errorCode, String errorMessage) {
                cachedRewardedPlacementId = null;
                listener.onRewardedAdLoadFailed(toLoadError(errorCode, errorMessage));
            }
        });
    }

    @Override
    public void showRewardedAd(final MaxAdapterResponseParameters parameters, @Nullable final Activity activity,
            final MaxRewardedAdapterListener listener) {
        final String placementId = parameters.getThirdPartyAdPlacementId();
        final String pid = placementId != null ? placementId : "";
        final AtomicBoolean rewarded = new AtomicBoolean(false);
        final AtomicBoolean displayed = new AtomicBoolean(false);
        log("Showing Bidinfluence rewarded ad for placement: " + pid + "...");

        if (!isSdkReady()) {
            listener.onRewardedAdDisplayFailed(MaxAdapterError.NOT_INITIALIZED);
            return;
        }

        if (cachedRewardedPlacementId == null || !cachedRewardedPlacementId.equals(pid)) {
            listener.onRewardedAdDisplayFailed(MaxAdapterError.INVALID_LOAD_STATE);
            return;
        }

        bindSession(activity, parameters);
        configureReward(parameters);

        BidinfluenceSDK.showRewardedVideoAd(pid, new AdCallback() {
            @Override
            public void onAdLoading(String placementId) {
            }

            @Override
            public void onAdLoaded(String placementId) {
            }

            @Override
            public void onAdDisplayed(String placementId) {
                if (displayed.compareAndSet(false, true)) {
                    listener.onRewardedAdDisplayed();
                }
            }

            @Override
            public void onAdClicked(String placementId) {
                listener.onRewardedAdClicked();
            }

            @Override
            public void onUserRewarded(String placementId) {
                if (rewarded.compareAndSet(false, true)) {
                    listener.onUserRewarded(getReward());
                }
            }

            @Override
            public void onVideoAdCompleted(String placementId) {
            }

            @Override
            public void onVideoAdSkipped(String placementId) {
            }

            @Override
            public void onAdClosed(String placementId) {
                cachedRewardedPlacementId = null;
                listener.onRewardedAdHidden();
            }

            @Override
            public void onAdFailed(String placementId, int errorCode, String errorMessage) {
                cachedRewardedPlacementId = null;
                listener.onRewardedAdDisplayFailed(new MaxAdapterError(
                        MaxAdapterError.AD_DISPLAY_FAILED.getCode(),
                        errorMessage != null ? errorMessage : "Rewarded display failed"));
            }
        });
    }
}
