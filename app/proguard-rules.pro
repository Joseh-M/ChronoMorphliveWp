# Keep models
-keep class com.chronomorph.livewp.models.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Media3
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
