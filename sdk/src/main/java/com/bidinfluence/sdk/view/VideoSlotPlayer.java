package com.bidinfluence.sdk.view;

import android.view.View;
import android.view.ViewGroup;

import com.bidinfluence.sdk.models.video.VideoAdSlot;

/**
 * Plays one {@link VideoAdSlot} (no pod logic).
 */
public interface VideoSlotPlayer {

    interface Listener {
        void onPrepared(VideoAdSlot slot);

        void onStarted(VideoAdSlot slot);

        void onProgress(VideoAdSlot slot, long positionMs, long durationMs);

        void onCompleted(VideoAdSlot slot);

        void onSkipped(VideoAdSlot slot);

        void onError(VideoAdSlot slot, Throwable error);

        /** First painted video frame (may be absent on some emulator surfaces). */
        default void onFirstFrame(VideoAdSlot slot) {}
    }

    View getView();

    void attach(ViewGroup container);

    void play(VideoAdSlot slot);

    void pause();

    void resume();

    void skip();

    void stop();

    void release();

    void setMuted(boolean muted);

    void setListener(Listener listener);
}
