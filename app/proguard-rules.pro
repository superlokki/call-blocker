# Strip debug, verbose, and warning logs in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int w(...);
}

# Keep enum names used by Room TypeConverters (stored as strings in DB)
-keepnames enum com.example.callblocker.data.BlockingAction
-keepnames enum com.example.callblocker.service.VerificationStatus
