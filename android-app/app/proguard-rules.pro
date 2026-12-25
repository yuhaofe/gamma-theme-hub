-keep class com.yuhaofe.gammathemehub.nativebridge.** { *; }
-keep class com.yuhaofe.gammathemehub.model.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*, InnerClasses, Signature
