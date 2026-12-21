# Keep only the Javascript bridge methods the playable creative calls by name.
-keepclassmembers class com.bidinfluence.sdk.view.PlayableWebView$PlayableBridge {
    @android.webkit.JavascriptInterface <methods>;
}
