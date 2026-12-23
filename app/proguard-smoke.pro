# CI release smoke test only. AndroidJUnitRunner and the test code call Kotlin stdlib and androidx.tracing,
# which come from the app APK; keep them as the test APK expects them. The app's own classes are still minified.
-keep class kotlin.** { *; }
-keep class androidx.tracing.** { *; }
