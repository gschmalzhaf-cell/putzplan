# Keep kotlinx.serialization generated serializers & annotations
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class com.putzplan.app.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.putzplan.app.**$$serializer { *; }
-keepclassmembers class com.putzplan.app.** {
    *** Companion;
}
-keep @kotlinx.serialization.Serializable class com.putzplan.app.** { *; }

# Keep Room database & generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.putzplan.app.data.** { *; }
-keep class com.putzplan.app.data.*_Impl { *; }

# Keep WorkManager CoroutineWorker constructors
-keep class com.putzplan.app.notifications.** extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
