# ZeitPlaner ProGuard / R8 rules

# Room stores some enums and lists through TypeConverters that call name()/valueOf().
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep entity field names for Room generated adapters.
-keepclassmembers class de.zeitplaner.app.data.local.** {
    <fields>;
}

# Hilt, Room, WorkManager and Play Services ship their own consumer rules.
