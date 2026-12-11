# Keep Room database, DAO, and entities intact under R8
-keep class * extends androidx.room.RoomDatabase
-keep class com.drinktracker.app.data.local.** { *; }

# Keep WorkManager workers instantiated via reflection
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Glance ActionCallback implementations instantiated via reflection
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
