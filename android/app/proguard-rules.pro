# Keep JNI native bridge methods called by libsavewave_core.so
-keep class com.kuberbassi.savewave.bridge.SavewaveRustBridge {
    native <methods>;
    public static <methods>;
}

# Keep youtubedl-android and ffmpeg runtime classes
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-dontwarn org.apache.commons.**

# Keep background update worker & receivers invoked via manifest / WorkManager
-keep class com.kuberbassi.savewave.updater.UpdateCheckWorker { *; }
-keep class com.kuberbassi.savewave.updater.InstallResultReceiver { *; }
-keep class com.kuberbassi.savewave.updater.BootReceiver { *; }
-dontwarn kotlin.annotations.**
