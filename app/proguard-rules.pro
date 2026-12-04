# Strip debug and verbose logs in release builds (keep Log.w for operational warnings)
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}

# Keep enum names used by Room TypeConverters and DataStore (stored as strings)
-keepnames enum com.example.callblocker.data.BlockingAction
-keepnames enum com.example.callblocker.data.BlockReason
-keepnames enum com.example.callblocker.data.FilterMode

# Keep enum names for diagnostic logging (not DB-persisted)
-keepnames enum com.example.callblocker.service.VerificationStatus
