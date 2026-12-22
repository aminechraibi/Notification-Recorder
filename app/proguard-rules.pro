# Preserve line numbers for useful crash diagnostics while hiding source filenames
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities, DAOs, and generated database implementation
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class com.example.data.local.** { *; }

# Keep NotificationListenerService and MainActivity referenced from AndroidManifest.xml
-keep class com.example.service.NotificationRecorderService { *; }
-keep class com.example.MainActivity { *; }

# DataStore Preferences protobuf lite
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# Strip debug/verbose log calls from release builds to reduce overhead
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
