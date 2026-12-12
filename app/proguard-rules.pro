# Keep Room database, generated _Impl subclasses, entities, and DAOs
-keep class * extends androidx.room.RoomDatabase
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
    public <methods>;
}
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Keep WorkManager CoroutineWorker constructors for reflection instantiation
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Jetpack Glance ActionCallback implementations instantiated via reflection
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# Keep enum constants, values(), and valueOf(String) for DataStore preferences and JSON backups
-keep enum com.drinktracker.app.data.preferences.** { *; }
-keepclassmembers enum com.drinktracker.app.data.preferences.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
