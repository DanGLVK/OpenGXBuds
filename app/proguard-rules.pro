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

# Glance constructs ActionCallbacks reflectively with a no-argument constructor.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# WorkManager instantiates InputMerger subclasses reflectively with a no-argument
# constructor. Without this, release builds fail Glance's widget session work with
# "Class<androidx.work.OverwritingInputMerger> has no zero argument constructor".
-keep class * extends androidx.work.InputMerger {
    public <init>();
}

# Compose 1.14 reads these flag holders through their fields, and R8 (full mode)
# strips the classes as unused: the result is a NoClassDefFoundError for
# ComposeUiFlags on the first pointer event, which is exactly what shipped in
# the first release build. Keep both flag holders whole.
-keep class androidx.compose.ui.ComposeUiFlags { *; }
-keep class androidx.compose.ui.AndroidComposeUiFlags { *; }
