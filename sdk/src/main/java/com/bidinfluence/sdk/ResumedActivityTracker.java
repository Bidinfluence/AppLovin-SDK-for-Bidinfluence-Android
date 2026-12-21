package com.bidinfluence.sdk;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;

import java.lang.ref.WeakReference;

/**
 * Remembers the resumed activity so ad dialogs open on the screen the user is on,
 * not the activity that happened to call {@code initialize}.
 */
final class ResumedActivityTracker {

    private static volatile WeakReference<Activity> resumed = new WeakReference<>(null);
    private static volatile boolean installed;

    private ResumedActivityTracker() {
    }

    static void install(Context context) {
        if (installed || context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (!(appContext instanceof Application)) {
            return;
        }
        installed = true;
        ((Application) appContext).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                resumed = new WeakReference<>(activity);
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
                Activity current = resumed.get();
                if (current == activity) {
                    resumed = new WeakReference<>(null);
                }
            }

            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(Activity activity) {
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }
        });
    }

    static Activity get() {
        Activity activity = resumed.get();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        return activity;
    }
}
