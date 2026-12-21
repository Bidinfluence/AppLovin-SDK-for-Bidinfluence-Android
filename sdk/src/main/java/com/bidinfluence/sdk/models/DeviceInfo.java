package com.bidinfluence.sdk.models;

/**
 * Immutable device information model.
 * Includes device info, app info, and GDPR/CCPA/COPPA compliance fields.
 */
public class DeviceInfo {

    private final String bundle;
    private final String appName;
    private final String appStoreUrl;
    private final String language;
    private final int deviceWidth;
    private final int deviceHeight;
    private final String userAgent;
    private final String ifa;
    private final int dnt;
    private final String appVersion;
    /** Publisher user ID for SSP {@code user_id} / postbacks; may be null. */
    private final String userId;

    /** {@code null} means applicability is unknown and must not be sent as 0. */
    private final Integer gdpr;
    private final String gdprConsent;
    private final String usPrivacy;
    /** {@code null} means unset and must not be sent as 0. */
    private final Boolean coppa;

    private static final int DEFAULT_GDPR = 0;
    private static final String DEFAULT_GDPR_CONSENT = "";
    private static final String DEFAULT_US_PRIVACY = "";
    private static final boolean DEFAULT_COPPA = false;

    /**
     * Full constructor with all fields.
     */
    public DeviceInfo(String bundle, String appName, String appStoreUrl, String language,
                      int deviceWidth, int deviceHeight, String userAgent, String ifa,
                      int dnt, String appVersion, String userId,
                      Integer gdpr, String gdprConsent, String usPrivacy, Boolean coppa) {
        this.bundle = bundle;
        this.appName = appName;
        this.appStoreUrl = appStoreUrl;
        this.language = language;
        this.deviceWidth = deviceWidth;
        this.deviceHeight = deviceHeight;
        this.userAgent = userAgent;
        this.ifa = ifa;
        this.dnt = dnt;
        this.appVersion = appVersion;
        this.userId = userId;
        this.gdpr = gdpr;
        this.gdprConsent = gdprConsent;
        this.usPrivacy = usPrivacy;
        this.coppa = coppa;
    }

    /**
     * Full constructor without publisher user ID (null).
     */
    public DeviceInfo(String bundle, String appName, String appStoreUrl, String language,
                      int deviceWidth, int deviceHeight, String userAgent, String ifa,
                      int dnt, String appVersion,
                      int gdpr, String gdprConsent, String usPrivacy, boolean coppa) {
        this(bundle, appName, appStoreUrl, language, deviceWidth, deviceHeight,
                userAgent, ifa, dnt, appVersion, null,
                gdpr, gdprConsent, usPrivacy, coppa);
    }

    /**
     * Simplified constructor with GDPR/CCPA/COPPA defaults.
     */
    public DeviceInfo(String bundle, String appName, String appStoreUrl, String language,
                      int deviceWidth, int deviceHeight, String userAgent, String ifa,
                      int dnt, String appVersion) {
        this(bundle, appName, appStoreUrl, language, deviceWidth, deviceHeight,
                userAgent, ifa, dnt, appVersion, null,
                DEFAULT_GDPR, DEFAULT_GDPR_CONSENT, DEFAULT_US_PRIVACY, DEFAULT_COPPA);
    }

    public String getBundle() {
        return bundle;
    }

    public String getAppName() {
        return appName;
    }

    public String getAppStoreUrl() {
        return appStoreUrl;
    }

    public String getLanguage() {
        return language;
    }

    public int getDeviceWidth() {
        return deviceWidth;
    }

    public int getDeviceHeight() {
        return deviceHeight;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public String getIfa() {
        return ifa;
    }

    public int getDnt() {
        return dnt;
    }

    public String getAppVersion() {
        return appVersion;
    }

    /** Publisher user ID for {@code user_id} query param; may be null. */
    public String getUserId() {
        return userId;
    }

    /** Wire value for {@code gdpr}, or null when applicability is unknown. */
    public String getGdpr() {
        return gdpr == null ? null : String.valueOf(gdpr);
    }

    public String getGdprConsent() {
        return gdprConsent;
    }

    public String getUsPrivacy() {
        return usPrivacy;
    }

    /** {@code "1"}, {@code "0"}, or null when COPPA was not set. */
    public String isCoppa() {
        if (coppa == null) {
            return null;
        }
        return coppa ? "1" : "0";
    }
}
