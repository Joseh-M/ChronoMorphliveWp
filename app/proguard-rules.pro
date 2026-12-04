# Add project-specific ProGuard / R8 rules here.
# By default, Android keeps manifest components (Activities, Services, etc.).

-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

