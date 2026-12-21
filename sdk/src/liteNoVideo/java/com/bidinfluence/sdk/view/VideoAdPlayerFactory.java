package com.bidinfluence.sdk.view;

import android.content.Context;

import com.bidinfluence.sdk.config.VideoPlayerProvider;

/**
 * Lite build: never loads IMA / Media3 types.
 */
public final class VideoAdPlayerFactory {

    private VideoAdPlayerFactory() {
    }

    public static boolean isVideoSupported() {
        return false;
    }

    public static BidinfluenceVideoAdPlayer create(Context context, String adm, String vastRedirectUrl,
            VideoPlayerProvider videoPlayerProvider) {
        return new LiteVideoAdStub(context);
    }
}
