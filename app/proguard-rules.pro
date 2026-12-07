# Methods called from JavaScript in the hidden WebView.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
