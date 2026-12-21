-keepattributes *Annotation*
-keepclassmembers class com.jaidimusic.app.MainActivity$JaidiBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**
