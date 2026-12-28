# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepnames class kotlinx.coroutines.android.AndroidExceptionPreHandler {}
-keepnames class kotlinx.coroutines.android.AndroidDispatcherFactory {}

# Keep enum values()/valueOf() for persisted/synced IDs and GoalAxis.valueOf()
-keepclassmembers enum de.robinrehbein.punkt.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# WorkManager instantiates DailyReminderWorker by reflection
-keep class de.robinrehbein.punkt.notify.DailyReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Absturzberichte aus dem Store brauchen Zeilennummern; den Dateinamen
# ersetzt R8, die Mapping-Datei im Bundle löst ihn wieder auf.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
