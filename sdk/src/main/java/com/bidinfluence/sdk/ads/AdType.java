package com.bidinfluence.sdk.ads;

import android.net.Uri;

import com.bidinfluence.sdk.models.DeviceInfo;

public interface AdType {

    enum Type {
        IMAGE,
        VIDEO,
        NATIVE,
    }

    Uri buildRequestUrl(DeviceInfo deviceInfo);
}
