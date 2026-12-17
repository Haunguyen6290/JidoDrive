-keep class org.lsposed.hiddenapibypass.** { *; }
-keepclassmembers class android.app.ActivityOptions { *; }
-keep class com.jido.drive.service.** { *; }
-keep class com.jido.drive.model.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

# osmdroid map
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# JidoTalk Voice Assistant Engine (VoiceInteractionService, WorkManager, DataStore, GMS Location)
-keep class com.jido.drive.voice.** { *; }
-keep class androidx.work.** { *; }
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**
