package com.bidinfluence.sdk.ads;

import android.net.Uri;

import com.bidinfluence.sdk.models.DeviceInfo;
import com.bidinfluence.sdk.network.VideoAdUrlBuilder;

public class VideoAdType implements AdType {
    private final String placementId;

    public VideoAdType(String placementId) {
        this.placementId = placementId;
    }

    @Override
    public Uri buildRequestUrl(DeviceInfo deviceInfo) {
        return new VideoAdUrlBuilder(placementId, deviceInfo).build();
    }
}

