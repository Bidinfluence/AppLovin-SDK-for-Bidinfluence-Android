package com.bidinfluence.sdk.device.providers;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import androidx.core.util.Consumer;

import com.bidinfluence.sdk.config.SDKConfig;
import com.bidinfluence.sdk.consent.ConsentManager;
import com.bidinfluence.sdk.models.AdInfo;
import com.bidinfluence.sdk.models.DeviceInfo;
import com.bidinfluence.sdk.privacy.AaidCache;
import com.bidinfluence.sdk.privacy.AdvertisingIdDecision;
import com.bidinfluence.sdk.privacy.AdvertisingIdFetcher;
import com.bidinfluence.sdk.privacy.AdvertisingIdPolicy;
import com.bidinfluence.sdk.privacy.PrivacyResolver;
import com.bidinfluence.sdk.privacy.PrivacyState;
import com.bidinfluence.sdk.utils.SDKLogger;
import com.google.android.gms.ads.identifier.AdvertisingIdClient;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class DeviceInfoProvider {

    private final Context context;
    private final ConsentManager consentManager;
    private volatile SDKConfig config;
    private volatile boolean privacyOverridesSet;
    private volatile Boolean overrideHasUserConsent;
    private volatile Boolean overrideDoNotSell;
    private volatile Boolean overrideCoppa;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "bidinfluence-device-info");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean refreshQueued = new AtomicBoolean(false);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final AaidCache aaidCache = new AaidCache();
    private volatile Consumer<DeviceInfo> deviceInfoListener;

    public DeviceInfoProvider(Context context, SDKConfig config) {
        this.context = context.getApplicationContext();
        this.consentManager = new ConsentManager(context);
        this.config = config;
        if (config != null) {
            consentManager.setDebugConsentGeography(config.isEnableDebugMode());
        }
        this.consentManager.setChangeListener(this::onPrivacyChanged);
    }

    public void updateConfig(SDKConfig config) {
        this.config = config;
        if (config != null) {
            consentManager.setDebugConsentGeography(config.isEnableDebugMode());
        }
        invalidateAdvertisingId();
    }

    public void setDeviceInfoListener(Consumer<DeviceInfo> deviceInfoListener) {
        this.deviceInfoListener = deviceInfoListener;
    }

    public void unregister() {
        consentManager.unregisterPreferenceListener();
        executor.shutdownNow();
    }

    public ConsentManager getConsentManager() {
        return consentManager;
    }

    public void getDeviceInfoAsync(Consumer<DeviceInfo> callback) {
        refreshAsync(callback);
    }

    public void getDeviceInfoWithCurrentConsent(Consumer<DeviceInfo> callback) {
        invalidateAdvertisingId();
        refreshAsync(callback);
    }

    /**
     * Request snapshot that never returns a cached AAID after the permission changed.
     * Does not call AdvertisingIdClient on the caller thread.
     */
    public DeviceInfo snapshotForRequest() {
        PrivacyState state = currentPrivacy();
        AdvertisingIdDecision decision = AdvertisingIdPolicy.decide(state);
        String ifa = aaidCache.ifaFor(state);
        int dnt = ifa != null ? 0 : 1;
        SDKLogger.d("DeviceInfoProvider", "AAID " + decision.outcome + " reason=" + decision.reason
                + " ifaPresent=" + (ifa != null));
        return buildDeviceInfo(state, ifa, dnt);
    }

    private void onPrivacyChanged() {
        invalidateAdvertisingId();
        DeviceInfo stripped = snapshotForRequest();
        publish(stripped);
        refreshAsync(null);
    }

    private void invalidateAdvertisingId() {
        aaidCache.clear();
    }

    private void refreshAsync(Consumer<DeviceInfo> callback) {
        if (!refreshQueued.compareAndSet(false, true)) {
            if (callback != null) {
                mainHandler.post(() -> callback.accept(snapshotForRequest()));
            }
            return;
        }
        executor.execute(() -> {
            try {
                PrivacyState initial = currentPrivacy();
                AdvertisingIdFetcher.Result result = AdvertisingIdFetcher.fetch(
                        initial,
                        this::currentPrivacy,
                        this::readAdvertisingId);
                PrivacyState latest = currentPrivacy();
                AdvertisingIdDecision latestDecision = AdvertisingIdPolicy.decide(latest);
                if (result.ifa != null && latestDecision.outcome == AdvertisingIdDecision.Outcome.ALLOWED) {
                    aaidCache.store(result.ifa, latest.aaidFingerprint());
                } else {
                    aaidCache.clear();
                }
                String ifa = aaidCache.ifaFor(latest);
                DeviceInfo info = buildDeviceInfo(latest, ifa, ifa != null ? 0 : 1);
                SDKLogger.d("DeviceInfoProvider", "AAID refresh " + latestDecision.outcome
                        + " reason=" + latestDecision.reason
                        + " ifaPresent=" + (ifa != null)
                        + " gdpr=" + (latest.gdpr == null ? "unknown" : latest.gdpr));
                publish(info);
                if (callback != null) {
                    mainHandler.post(() -> callback.accept(info));
                }
            } finally {
                refreshQueued.set(false);
            }
        });
    }

    private void publish(DeviceInfo info) {
        Consumer<DeviceInfo> listener = deviceInfoListener;
        if (listener == null || info == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listener.accept(info);
        } else {
            mainHandler.post(() -> listener.accept(info));
        }
    }

    public void setPrivacyOverrides(Boolean hasUserConsent, Boolean doNotSell, Boolean coppa) {
        this.overrideHasUserConsent = hasUserConsent;
        this.overrideDoNotSell = doNotSell;
        this.overrideCoppa = coppa;
        this.privacyOverridesSet = true;
        onPrivacyChanged();
    }

    public PrivacyState currentPrivacy() {
        PrivacyState resolved = PrivacyResolver.resolve(config, consentManager.currentSnapshot());
        if (!privacyOverridesSet) {
            return resolved;
        }
        return new PrivacyState(
                resolved.gdpr,
                resolved.tcString,
                resolved.additionalConsent,
                resolved.gppString,
                resolved.usPrivacy,
                overrideHasUserConsent != null ? overrideHasUserConsent : resolved.hasUserConsent,
                overrideCoppa != null ? overrideCoppa : resolved.coppa,
                overrideDoNotSell != null ? overrideDoNotSell : resolved.doNotSell,
                resolved.cmpGdprApplies);
    }

    private AdInfo readAdvertisingId() throws Exception {
        AdvertisingIdClient.Info idInfo = AdvertisingIdClient.getAdvertisingIdInfo(context);
        return new AdInfo(idInfo.getId(), idInfo.isLimitAdTrackingEnabled());
    }

    private DeviceInfo buildDeviceInfo(PrivacyState state, String ifa, int dnt) {
        SDKConfig current = config;
        String bundle = current != null ? current.getAppId() : null;
        String appName = current != null ? current.getAppName() : null;
        String appStoreUrl = "https://play.google.com/store/apps/details?id=" + bundle;
        String language = current != null ? current.getLanguage() : null;
        DisplayMetrics metrics = getDisplayMetrics();
        String userAgent = current != null ? current.getUserAgent() : null;
        String appVersion = current != null ? current.getAppVersion() : null;
        String userId = current != null ? current.getUserId() : null;
        return new DeviceInfo(
                bundle,
                appName,
                appStoreUrl,
                language,
                metrics.widthPixels,
                metrics.heightPixels,
                userAgent,
                ifa,
                dnt,
                appVersion,
                userId,
                state.gdpr,
                state.tcString,
                state.usPrivacy,
                state.coppa);
    }

    private DisplayMetrics getDisplayMetrics() {
        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null && wm.getDefaultDisplay() != null) {
            try {
                wm.getDefaultDisplay().getRealMetrics(metrics);
            } catch (Exception e) {
                wm.getDefaultDisplay().getMetrics(metrics);
            }
        } else {
            metrics.setTo(context.getResources().getDisplayMetrics());
        }
        return metrics;
    }
}
