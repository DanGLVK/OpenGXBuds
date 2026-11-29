# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /home/dan2/Android/Sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.

# Room
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <init>(...);
}

# Preserve Room DAO methods
-keep interface * {
    @androidx.room.* <methods>;
}

# Preserve Room entities
-keep class com.galaxybuds.client.model.database.** { *; }

# Kotlin Serialization
-keepattributes *Annotation*, EnclosingMethod, Signature
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable *;
}

# Material 3 and Compose (usually handled by AGP, but keeping common rules)
-keep class androidx.compose.material3.** { *; }
-keep class androidx.compose.ui.platform.** { *; }

# Bluetooth standard rules
-keep class android.bluetooth.** { *; }
