package com.bidinfluence.sdk.view;

import android.app.Activity;
import android.app.Dialog;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.bidinfluence.sdk.ads.VideoAdFormat;
import com.bidinfluence.sdk.config.VideoPlayerProvider;
import com.bidinfluence.sdk.interfaces.AdCallback;
import com.bidinfluence.sdk.models.enums.AdPosition;
import com.bidinfluence.sdk.models.PlayableAdConfig;
import com.bidinfluence.sdk.models.video.GamifiedEndCardConfig;
import com.bidinfluence.sdk.models.video.VastCompanion;
import com.bidinfluence.sdk.models.video.VastPreview;
import com.bidinfluence.sdk.models.video.VideoAdSlot;
import com.bidinfluence.sdk.models.video.VideoPlaybackPlan;
import com.bidinfluence.sdk.openrtb.PodDurationValidator;
import com.bidinfluence.sdk.openrtb.PoddedPlaybackPlanBuilder;
import com.bidinfluence.sdk.openrtb.VideoPodConfig;
import com.bidinfluence.sdk.utils.SDKLogger;
import com.bidinfluence.sdk.utils.VastParser;
import com.bidinfluence.sdk.utils.VideoPlaybackPlanBuilder;
import com.bidinfluence.sdk.video.PostVideoPolicy;
import com.bidinfluence.sdk.video.RewardState;
import com.bidinfluence.sdk.video.VideoUiDefaults;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Orchestrates advanced video experiences:
 * <ul>
 *   <li>VAST ad pod — multiple short clips in one placement ("Ad X of Y")</li>
 *   <li>Gamified triple-page — intro video → playable mini-game → optional end card</li>
 * </ul>
 */
public final class VideoExperienceHelper {

    private static final String TAG = "VideoExperienceHelper";

    private enum SessionEnd { NONE, COMPLETED, SKIPPED, FAILED }

    private VideoExperienceHelper() {
    }

    /**
     * Shows a VAST ad pod (sequential short videos) in a fullscreen dialog.
     */
    public static void showAdPodInDialog(
            Activity activity,
            String placementId,
            String adm,
            String clickUrl,
            AdPosition position,
            VideoAdFormat format,
            AdCallback callback,
            VideoPlayerProvider videoPlayerProvider) {

        VideoPlaybackPlan plan = VideoPlaybackPlanBuilder.build(adm);
        SDKLogger.d(TAG, "Ad pod plan type=" + plan.getType() + " ads=" + plan.getTotalAds());
        if (plan.isEmpty() || !plan.isPodPlayback()) {
            callback.onAdFailed(placementId, -1, "Not a VAST ad pod");
            return;
        }
        showAdPodWithPlan(activity, placementId, plan, clickUrl, position, format, callback, videoPlayerProvider);
    }

    /**
     * Shows a pre-built pod playback plan (VAST or OpenRTB-enriched) in a fullscreen dialog.
     */
    public static void showAdPodWithPlan(
            Activity activity,
            String placementId,
            VideoPlaybackPlan plan,
            String clickUrl,
            AdPosition position,
            VideoAdFormat format,
            AdCallback callback,
            VideoPlayerProvider videoPlayerProvider) {
        showAdPodWithPlan(activity, placementId, plan, clickUrl, position, format, callback,
                videoPlayerProvider, VideoPodConfig.defaults(), false);
    }

    /**
     * Shows a pre-built pod playback plan (VAST or OpenRTB-enriched) in a fullscreen dialog.
     */
    public static void showAdPodWithPlan(
            Activity activity,
            String placementId,
            VideoPlaybackPlan plan,
            String clickUrl,
            AdPosition position,
            VideoAdFormat format,
            AdCallback callback,
            VideoPlayerProvider videoPlayerProvider,
            VideoPodConfig podConfig) {
        showAdPodWithPlan(activity, placementId, plan, clickUrl, position, format, callback,
                videoPlayerProvider, podConfig, false);
    }

    /**
     * Shows a pre-built pod playback plan (VAST or OpenRTB-enriched) in a fullscreen dialog.
     *
     * @param autoClose when {@code true}, dismiss immediately after pod complete/skip
     */
    public static void showAdPodWithPlan(
            Activity activity,
            String placementId,
            VideoPlaybackPlan plan,
            String clickUrl,
            AdPosition position,
            VideoAdFormat format,
            AdCallback callback,
            VideoPlayerProvider videoPlayerProvider,
            VideoPodConfig podConfig,
            boolean autoClose) {

        if (plan == null || plan.isEmpty() || !plan.isPodPlayback()) {
            callback.onAdFailed(placementId, -1, "Not a playable ad pod");
            return;
        }

        VideoPodConfig effectivePodConfig = podConfig != null ? podConfig : VideoPodConfig.defaults();
        PodDurationValidator.Result durationResult = PodDurationValidator.validatePod(
                plan.getOpenRtbPodContext(),
                plan.getSlots(),
                effectivePodConfig.getDurationValidationMode());
        if (plan.isOpenRtbPodded()) {
            PoddedPlaybackPlanBuilder.fireDurationMismatchIfNeeded(
                    callback, placementId, plan, durationResult);
        }

        AtomicReference<SessionEnd> sessionEnd = new AtomicReference<>(SessionEnd.NONE);
        AtomicBoolean adClosedEmitted = new AtomicBoolean(false);
        AtomicBoolean endCardShown = new AtomicBoolean(false);
        AtomicBoolean anyVideoPlayed = new AtomicBoolean(false);
        AtomicBoolean legacyCompletedEmitted = new AtomicBoolean(false);
        AtomicBoolean legacySkippedEmitted = new AtomicBoolean(false);
        AtomicBoolean legacyStartedEmitted = new AtomicBoolean(false);
        AtomicBoolean podStartedEmitted = new AtomicBoolean(false);
        AtomicBoolean closing = new AtomicBoolean(false);
        RewardState rewardState = new RewardState();

        String podId = plan.getOpenRtbPodContext() != null
                ? plan.getOpenRtbPodContext().getPodId()
                : null;
        long expectedPodMs = plan.getExpectedPodDurationMs() != null
                ? plan.getExpectedPodDurationMs()
                : (plan.getTotalDurationMs() != null ? plan.getTotalDurationMs() : 0L);

        Runnable emitAdClosed = () -> {
            if (adClosedEmitted.compareAndSet(false, true)) {
                callback.onAdClosed(placementId);
            }
        };

        GamifiedEndCardConfig endCardConfig = GamifiedEndCardConfig.fromPreview(
                plan.getEndCardPreview(),
                "Install Now",
                firstNonEmpty(
                        plan.getEndCardPreview() != null ? plan.getEndCardPreview().getClickUrl() : null,
                        clickUrl));

        Dialog dialog = createDialog(activity, position);
        FrameLayout container = new FrameLayout(activity);
        container.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setContentView(container);

        VideoInterstitialOverlay overlay = VideoInterstitialOverlay.attach(container);

        VastAdPodPlayer podPlayer = new VastAdPodPlayer(
                activity, clickUrl, videoPlayerProvider, effectivePodConfig.getSkipPolicy());
        podPlayer.getController().setContinueOnSlotError(effectivePodConfig.isContinueOnSlotError());
        podPlayer.setShowPodCounter(effectivePodConfig.isShowPodCounter());
        podPlayer.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        container.addView(podPlayer.asViewGroup(), 0);

        GamifiedEndCard gamifiedEndCard = new DefaultGamifiedEndCard(activity, container, podPlayer, overlay);

        Runnable closeAdSession = () -> {
            if (!closing.compareAndSet(false, true)) {
                return;
            }
            activity.runOnUiThread(() -> {
                try {
                    gamifiedEndCard.destroy();
                } catch (Throwable ignored) {
                }
                cleanupOverlay(podPlayer, overlay, null);
                if (dialog.isShowing()) {
                    dialog.dismiss();
                } else {
                    emitAdClosed.run();
                }
            });
        };

        Runnable showEndCard = () -> {
            if (!anyVideoPlayed.get()) {
                SDKLogger.d(TAG, "Skipping end card — no video played successfully");
                closeAdSession.run();
                return;
            }
            PostVideoPolicy.Action action = PostVideoPolicy.resolve(
                    autoClose,
                    endCardConfig.hasRenderableCompanion(),
                    false);
            SDKLogger.d(TAG, "Pod post-video action=" + action + " autoClose=" + autoClose);
            switch (action) {
                case AUTO_CLOSE:
                    closeAdSession.run();
                    return;
                case SHOW_END_CARD:
                    if (!endCardShown.compareAndSet(false, true)) {
                        return;
                    }
                    overlay.hide();
                    gamifiedEndCard.show(endCardConfig, new GamifiedEndCard.Listener() {
                        @Override
                        public void onEndCardShown() {
                            callback.onEndCardShown(placementId);
                        }

                        @Override
                        public void onCtaClicked(String ctaClickUrl) {
                            callback.onAdClicked(placementId);
                            callback.onInstallButtonClicked(placementId, endCardConfig.getCtaText());
                            openClickUrl(activity, ctaClickUrl);
                        }

                        @Override
                        public void onCloseRequested() {
                            closeAdSession.run();
                        }
                    });
                    return;
                case KEEP_LAST_FRAME:
                default:
                    VideoInterstitialUiHelper.showLastFrameClose(overlay, closeAdSession);
                    break;
            }
        };

        final boolean rewarded = format == VideoAdFormat.REWARDED;
        final VideoDialogRemoteUx.BackActions remoteActions = new VideoDialogRemoteUx.BackActions() {
            @Override
            public void onSkipFromBack() {
                podPlayer.skipVideo();
            }

            @Override
            public void onCloseFromBack() {
                closeAdSession.run();
            }

            @Override
            public void onAbandonFromBack() {
                closeAdSession.run();
            }
        };

        final VideoDialogRemoteUx.PlaybackControl playbackControl =
                new VideoDialogRemoteUx.PlaybackControl() {
                    @Override
                    public void pauseForConfirm() {
                        podPlayer.pausePlayback();
                    }

                    @Override
                    public void resumeAfterConfirm() {
                        podPlayer.resumePlayback();
                    }
                };

        overlay.setListener(new VideoInterstitialOverlay.Listener() {
            @Override
            public void onSkipRequested() {
                VideoDialogRemoteUx.requestSkip(
                        rewarded, remoteActions, activity, overlay, playbackControl);
            }

            @Override
            public void onCloseRequested() {
                closeAdSession.run();
            }
        });

        boolean openRtbPodded = plan.isOpenRtbPodded();

        podPlayer.setPodProgressListener((current, total, slot) -> {
            SDKLogger.d(TAG, "Pod ad " + current + "/" + total + " adId=" + slot.getAdId()
                    + " openRtbSlot=" + slot.getOpenRtbSlotInPod()
                    + " ordering=" + slot.getOrderingSource());
            anyVideoPlayed.set(true);
            if (openRtbPodded && podStartedEmitted.compareAndSet(false, true)) {
                callback.onVideoPodStarted(placementId, podId, total, expectedPodMs);
            }
            if (legacyStartedEmitted.compareAndSet(false, true)) {
                callback.onVideoAdStarted(placementId);
            }
            if (openRtbPodded) {
                int slotInPod = slot.getOpenRtbSlotInPod() != null ? slot.getOpenRtbSlotInPod() : current;
                callback.onVideoPodSlotStarted(
                        placementId, podId, slot.getOpenRtbImpId(), slotInPod, total, slot.getAdId());
            }
            callback.onVideoAdStarted(placementId, current, total, slot.getAdId());
            Long skipMs = slot.getSkipOffsetMs();
            com.bidinfluence.sdk.utils.VastSkipOffset skipSpec = skipMs == null
                    ? com.bidinfluence.sdk.utils.VastSkipOffset.absent()
                    : com.bidinfluence.sdk.utils.VastSkipOffset.timeSeconds((int) (skipMs / 1000L));
            int durationSec = slot.getDurationMs() != null
                    ? (int) (slot.getDurationMs() / 1000L)
                    : 0;
            VideoUiDefaults.SkipSchedule schedule =
                    VideoUiDefaults.resolveSkipSchedule(skipSpec, durationSec, format);
            activity.runOnUiThread(() ->
                    overlay.applySkipSchedule(schedule.skipAllowed, schedule.availableAfterSeconds));
        });

        podPlayer.setSlotLifecycleListener(new VastAdPodPlayer.SlotLifecycleListener() {
            @Override
            public void onSlotCompleted(int adIndex, int total, String adId) {
                if (openRtbPodded) {
                    VideoAdSlot slot = findSlotByIndex(plan, adIndex);
                    int slotInPod = slot != null && slot.getOpenRtbSlotInPod() != null
                            ? slot.getOpenRtbSlotInPod()
                            : adIndex;
                    String impId = slot != null ? slot.getOpenRtbImpId() : null;
                    callback.onVideoPodSlotCompleted(placementId, podId, impId, slotInPod, total, adId);
                }
                callback.onVideoAdCompleted(placementId, adIndex, total, adId);
            }

            @Override
            public void onSlotSkipped(int adIndex, int total, String adId) {
                rewardState.markPodSlotSkipped();
                callback.onVideoAdSkipped(placementId, adIndex, total, adId);
            }
        });

        podPlayer.setOnVideoCompletionListener(new BidinfluenceVideoAdPlayer.VideoCompletionListener() {
            @Override
            public void onVideoCompleted() {
                sessionEnd.compareAndSet(SessionEnd.NONE, SessionEnd.COMPLETED);
                int total = plan.getTotalAds();
                if (openRtbPodded) {
                    callback.onVideoPodCompleted(placementId, total);
                }
                if (legacyCompletedEmitted.compareAndSet(false, true)) {
                    callback.onVideoAdCompleted(placementId);
                }
                rewardState.maybeRewardPodComplete(format, callback, placementId);
                activity.runOnUiThread(showEndCard);
            }

            @Override
            public void onVideoSkipped() {
                sessionEnd.compareAndSet(SessionEnd.NONE, SessionEnd.SKIPPED);
                int total = plan.getTotalAds();
                if (openRtbPodded) {
                    callback.onVideoPodCompleted(placementId, total);
                }
                if (legacySkippedEmitted.compareAndSet(false, true)) {
                    callback.onVideoAdSkipped(placementId);
                }
                activity.runOnUiThread(showEndCard);
            }

            @Override
            public void onVideoStarted() {
                // Legacy onVideoAdStarted is emitted once from podProgressListener.
            }

            @Override
            public void onVideoClicked() {
                callback.onAdClicked(placementId);
            }

            @Override
            public void onVideoError(String message) {
                sessionEnd.compareAndSet(SessionEnd.NONE, SessionEnd.FAILED);
                callback.onAdFailed(placementId, -1, message != null ? message : "ad pod error");
                closeAdSession.run();
            }
        });

        dialog.setOnShowListener(d -> {
            callback.onAdDisplayed(placementId);
            podPlayer.post(() -> podPlayer.playPlan(plan));
        });

        boolean fullscreen = VideoUiDefaults.shouldShowFullscreen(activity, position);
        VideoDialogRemoteUx.install(
                dialog, overlay, remoteActions, fullscreen, rewarded, activity, playbackControl);

        dialog.setOnDismissListener(d -> {
            // Do not invent skip on unexpected dismiss — skip is set by player callbacks.
            closing.set(true);
            gamifiedEndCard.destroy();
            cleanupOverlay(podPlayer, overlay, null);
            emitAdClosed.run();
        });

        dialog.show();
        if (fullscreen) {
            configureFullscreen(dialog);
        }
        SDKLogger.d(TAG, "Ad pod dialog shown, clips=" + plan.getTotalAds()
                + " openRtbPodded=" + plan.isOpenRtbPodded()
                + " podType=" + plan.getOpenRtbPodType()
                + " autoClose=" + autoClose);
    }

    private static VideoAdSlot findSlotByIndex(VideoPlaybackPlan plan, int adIndex) {
        if (plan == null || adIndex < 1 || adIndex > plan.getTotalAds()) {
            return null;
        }
        return plan.getSlots().get(adIndex - 1);
    }

    /**
     * Gamified experience: intro video → playable mini-game → end card (if companion in VAST).
     */
    public static void showGamifiedInDialog(
            Activity activity,
            String placementId,
            String adm,
            String clickUrl,
            AdPosition position,
            VideoAdFormat format,
            AdCallback callback,
            VideoPlayerProvider videoPlayerProvider) {
        showGamifiedInDialog(activity, placementId, adm, clickUrl, position, format, callback,
                videoPlayerProvider, false);
    }

    /**
     * Gamified experience: intro video → playable mini-game → end card / last frame / auto-close.
     *
     * @param autoClose when {@code true}, closes after the full session (post mini-game), not after intro
     */
    public static void showGamifiedInDialog(
            Activity activity,
            String placementId,
            String adm,
            String clickUrl,
            AdPosition position,
            VideoAdFormat format,
            AdCallback callback,
            VideoPlayerProvider videoPlayerProvider,
            boolean autoClose) {

        PlayableAdConfig playableConfig = VastParser.parsePlayableConfig(adm);
        if (playableConfig == null) {
            callback.onAdFailed(placementId, -1, "Missing bidinfluencePlayable extension");
            return;
        }

        AtomicReference<SessionEnd> sessionEnd = new AtomicReference<>(SessionEnd.NONE);
        AtomicBoolean adClosedEmitted = new AtomicBoolean(false);
        AtomicBoolean endCardShown = new AtomicBoolean(false);
        AtomicBoolean playableStarted = new AtomicBoolean(false);
        AtomicBoolean introCompleted = new AtomicBoolean(false);
        AtomicBoolean closing = new AtomicBoolean(false);
        RewardState rewardState = new RewardState();

        Runnable emitAdClosed = () -> {
            if (adClosedEmitted.compareAndSet(false, true)) {
                callback.onAdClosed(placementId);
            }
        };

        VastCompanion companion = VastParser.getBestCompanion(adm);
        String endCardClick = firstNonEmpty(
                companion != null ? companion.getClickThroughUrl() : null,
                firstNonEmpty(VastParser.getCompanionClickThroughUrl(adm), clickUrl));
        com.bidinfluence.sdk.utils.VastSkipOffset skipOffsetSpec =
                com.bidinfluence.sdk.utils.VastSkipOffset.parseFromVast(adm);
        int creativeDurationSeconds =
                com.bidinfluence.sdk.utils.VastSkipOffset.parseLinearDurationSeconds(adm);
        final boolean rewarded = format == VideoAdFormat.REWARDED;
        VideoUiDefaults.SkipSchedule skipSchedule =
                VideoUiDefaults.resolveSkipSchedule(skipOffsetSpec, creativeDurationSeconds, format);
        VastPreview companionPreview = VastPreview.fromCompanion(companion);
        GamifiedEndCardConfig endCardConfig = GamifiedEndCardConfig.fromPreview(
                companionPreview,
                "Install Now",
                endCardClick);

        Dialog dialog = createDialog(activity, position);
        FrameLayout container = new FrameLayout(activity);
        container.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setContentView(container);

        VideoInterstitialOverlay overlay = VideoInterstitialOverlay.attach(container);
        overlay.setCloseButtonDismissesAd(false);
        BidinfluenceVideoAdPlayer[] playerRef = new BidinfluenceVideoAdPlayer[1];
        Runnable[] stopPlayableRef = new Runnable[1];
        GamifiedEndCard[] endCardRef = new GamifiedEndCard[1];

        Runnable closeAdSession = () -> {
            if (!closing.compareAndSet(false, true)) {
                return;
            }
            activity.runOnUiThread(() -> {
                if (endCardRef[0] != null) {
                    endCardRef[0].destroy();
                }
                if (stopPlayableRef[0] != null) {
                    try {
                        stopPlayableRef[0].run();
                    } catch (Throwable ignored) {
                    }
                }
                cleanupOverlay(playerRef[0], overlay, null);
                if (dialog.isShowing()) {
                    dialog.dismiss();
                } else {
                    emitAdClosed.run();
                }
            });
        };

        Runnable showEndCard = () -> {
            // After mini-game (or if playable skipped): apply autoClose / companion / keep UI.
            PostVideoPolicy.Action action = PostVideoPolicy.resolve(
                    autoClose,
                    endCardConfig.hasRenderableCompanion(),
                    false);
            SDKLogger.d(TAG, "Gamified post-session action=" + action + " autoClose=" + autoClose);
            switch (action) {
                case AUTO_CLOSE:
                    closeAdSession.run();
                    return;
                case SHOW_END_CARD:
                    if (!endCardShown.compareAndSet(false, true)) {
                        return;
                    }
                    BidinfluenceVideoAdPlayer player = playerRef[0];
                    overlay.hide();
                    endCardRef[0] = new DefaultGamifiedEndCard(activity, container, player, overlay);
                    endCardRef[0].show(endCardConfig, new GamifiedEndCard.Listener() {
                        @Override
                        public void onEndCardShown() {
                            callback.onEndCardShown(placementId);
                        }

                        @Override
                        public void onCtaClicked(String ctaClickUrl) {
                            callback.onAdClicked(placementId);
                            callback.onInstallButtonClicked(placementId, endCardConfig.getCtaText());
                            openClickUrl(activity, ctaClickUrl);
                        }

                        @Override
                        public void onCloseRequested() {
                            closeAdSession.run();
                        }
                    });
                    return;
                case KEEP_LAST_FRAME:
                default:
                    // Player already released for playable; keep container + manual close.
                    overlay.setCloseButtonDismissesAd(true);
                    VideoInterstitialUiHelper.showLastFrameClose(overlay, closeAdSession);
                    break;
            }
        };

        Runnable startPlayable = () -> {
            if (playableStarted.compareAndSet(false, true)) {
                activity.runOnUiThread(() -> {
                    // Linear video ended — do NOT auto-close; continue mini-game.
                    PostVideoPolicy.Action introAction = PostVideoPolicy.resolve(
                            autoClose,
                            endCardConfig.hasRenderableCompanion(),
                            true);
                    if (introAction != PostVideoPolicy.Action.CONTINUE_POST_VIDEO) {
                        SDKLogger.w(TAG, "Unexpected intro post-video action=" + introAction);
                    }
                    overlay.hide();
                    if (playerRef[0] != null) {
                        try {
                            playerRef[0].release();
                        } catch (Throwable ignored) {
                        }
                        container.removeView(playerRef[0].asViewGroup());
                        playerRef[0] = null;
                    }
                    Runnable onPlayableDone = showEndCard;
                    PlayableMiniGameView.Listener gameListener = new PlayableMiniGameView.Listener() {
                        @Override
                        public void onPlayableStarted() {
                            SDKLogger.d(TAG, "Playable phase started");
                        }

                        @Override
                        public void onPlayableCompleted(int score) {
                            SDKLogger.d(TAG, "Playable completed score=" + score);
                            rewardState.markPlayableCompleted();
                            rewardState.maybeRewardGamifiedComplete(
                                    format, callback, placementId, introCompleted.get());
                            onPlayableDone.run();
                        }

                        @Override
                        public void onPlayableSkipped() {
                            SDKLogger.d(TAG, "Playable skipped");
                            onPlayableDone.run();
                        }
                    };

                    if (playableConfig.hasWebPlayable()) {
                        PlayableWebView webPlayable = new PlayableWebView(activity, playableConfig);
                        webPlayable.setListener(new PlayableWebView.Listener() {
                            @Override
                            public void onPlayableStarted() {
                                gameListener.onPlayableStarted();
                            }

                            @Override
                            public void onPlayableCompleted(int score) {
                                gameListener.onPlayableCompleted(score);
                            }

                            @Override
                            public void onPlayableSkipped() {
                                gameListener.onPlayableSkipped();
                            }
                        });
                        stopPlayableRef[0] = webPlayable::stop;
                        container.addView(webPlayable, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT));
                        webPlayable.start();
                    } else {
                        PlayableMiniGameView game = new PlayableMiniGameView(activity, playableConfig, gameListener);
                        stopPlayableRef[0] = game::stop;
                        container.addView(game, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT));
                        game.start();
                    }
                });
            }
        };

        final VideoDialogRemoteUx.BackActions remoteActions = new VideoDialogRemoteUx.BackActions() {
            @Override
            public void onSkipFromBack() {
                if (playerRef[0] != null) {
                    playerRef[0].skipVideo();
                } else if (stopPlayableRef[0] != null) {
                    stopPlayableRef[0].run();
                    showEndCard.run();
                }
            }

            @Override
            public void onCloseFromBack() {
                closeAdSession.run();
            }

            @Override
            public void onAbandonFromBack() {
                closeAdSession.run();
            }
        };

        final VideoDialogRemoteUx.PlaybackControl gamifiedPlayback =
                new VideoDialogRemoteUx.PlaybackControl() {
                    @Override
                    public void pauseForConfirm() {
                        if (playerRef[0] != null) {
                            playerRef[0].pausePlayback();
                        }
                    }

                    @Override
                    public void resumeAfterConfirm() {
                        if (playerRef[0] != null) {
                            playerRef[0].resumePlayback();
                        }
                    }
                };

        overlay.setListener(new VideoInterstitialOverlay.Listener() {
            @Override
            public void onSkipRequested() {
                VideoDialogRemoteUx.requestSkip(
                        rewarded, remoteActions, activity, overlay, gamifiedPlayback);
            }

            @Override
            public void onCloseRequested() {
                if (playerRef[0] != null) {
                    playerRef[0].skipVideo();
                } else if (stopPlayableRef[0] != null) {
                    stopPlayableRef[0].run();
                    showEndCard.run();
                } else {
                    closeAdSession.run();
                }
            }
        });

        dialog.setOnShowListener(d -> {
            callback.onAdDisplayed(placementId);
            BidinfluenceVideoAdPlayer player = VideoAdPlayerFactory.create(activity, adm, clickUrl, videoPlayerProvider);
            playerRef[0] = player;
            player.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            container.addView(player.asViewGroup(), 0);

            player.setOnVideoCompletionListener(new BidinfluenceVideoAdPlayer.VideoCompletionListener() {
                @Override
                public void onVideoCompleted() {
                    sessionEnd.compareAndSet(SessionEnd.NONE, SessionEnd.COMPLETED);
                    introCompleted.set(true);
                    callback.onVideoAdCompleted(placementId);
                    startPlayable.run();
                }

                @Override
                public void onVideoSkipped() {
                    sessionEnd.compareAndSet(SessionEnd.NONE, SessionEnd.SKIPPED);
                    rewardState.markIntroSkipped();
                    callback.onVideoAdSkipped(placementId);
                    startPlayable.run();
                }

                @Override
                public void onVideoStarted() {
                    callback.onVideoAdStarted(placementId);
                    activity.runOnUiThread(() ->
                            overlay.applySkipSchedule(
                                    skipSchedule.skipAllowed, skipSchedule.availableAfterSeconds));
                }

                @Override
                public void onVideoFirstFrame() {
                    SDKLogger.d(TAG, "Gamified video first frame placement=" + placementId);
                }

                @Override
                public void onVideoClicked() {
                    callback.onAdClicked(placementId);
                }

                @Override
                public void onVideoError(String message) {
                    sessionEnd.compareAndSet(SessionEnd.NONE, SessionEnd.FAILED);
                    callback.onAdFailed(placementId, -1, message != null ? message : "video error");
                    closeAdSession.run();
                }
            });
            player.playVast(adm, false);
        });

        boolean fullscreen = VideoUiDefaults.shouldShowFullscreen(activity, position);
        VideoDialogRemoteUx.install(
                dialog, overlay, remoteActions, fullscreen, rewarded, activity, gamifiedPlayback);

        dialog.setOnDismissListener(d -> {
            // Do not invent skip on unexpected dismiss — skip is set by player callbacks.
            closing.set(true);
            if (endCardRef[0] != null) {
                endCardRef[0].destroy();
            }
            if (stopPlayableRef[0] != null) {
                stopPlayableRef[0].run();
            }
            cleanupOverlay(playerRef[0], overlay, null);
            emitAdClosed.run();
        });

        dialog.show();
        if (fullscreen) {
            configureFullscreen(dialog);
        }
        SDKLogger.d(TAG, "Gamified video dialog shown autoClose=" + autoClose);
    }

    private static Dialog createDialog(Activity activity, AdPosition position) {
        if (VideoUiDefaults.shouldShowFullscreen(activity, position)) {
            return new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        }
        return new Dialog(activity);
    }

    private static void configureFullscreen(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        window.setGravity(Gravity.CENTER);
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.setFlags(
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
        }
        androidx.core.view.ViewCompat.requestApplyInsets(window.getDecorView());
    }

    private static void cleanupOverlay(
            BidinfluenceVideoAdPlayer player,
            VideoInterstitialOverlay overlay,
            ImaNativeSkipBlocker blocker) {
        try {
            overlay.detach();
        } catch (Throwable ignored) {
        }
        if (blocker != null) {
            try {
                blocker.detach();
            } catch (Throwable ignored) {
            }
        }
        if (player != null) {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void openClickUrl(Activity activity, String clickUrl) {
        if (clickUrl == null || clickUrl.trim().isEmpty()) {
            return;
        }
        try {
            android.content.Intent intent = new android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(clickUrl.trim()));
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            SDKLogger.e(TAG, "Click-through failed: " + e.getMessage());
        }
    }

    private static String firstNonEmpty(String primary, String fallback) {
        if (primary != null && !primary.trim().isEmpty()) {
            return primary.trim();
        }
        if (fallback != null && !fallback.trim().isEmpty()) {
            return fallback.trim();
        }
        return null;
    }
}
