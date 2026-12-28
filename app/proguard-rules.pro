# ============================================================
# AdSkipper - R8 / ProGuard rules
# ============================================================

# ------------------------------------------------------------
# Annotation and generic metadata
# ------------------------------------------------------------

-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod
-keepattributes *Annotation*
-keepattributes Exceptions
-keepattributes SourceFile,LineNumberTable

# ------------------------------------------------------------
# Android application entry points
# ------------------------------------------------------------

-keep public class com.adskipper.app.AdSkipperApp {
    public <init>();
    public void onCreate();
}

-keep public class com.adskipper.app.MainActivity {
    public <init>();
}

# ------------------------------------------------------------
# Accessibility services
# ------------------------------------------------------------

-keep public class com.adskipper.app.accessibility.** extends android.accessibilityservice.AccessibilityService {
    public <init>();
    protected void onServiceConnected();
    public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent);
    public void onInterrupt();
    public boolean onUnbind(android.content.Intent);
    public void onDestroy();
}

# ------------------------------------------------------------
# Room database and generated implementations
# ------------------------------------------------------------

-keep class * extends androidx.room.RoomDatabase {
    *;
}

-keep class com.adskipper.app.**_Impl extends androidx.room.RoomDatabase {
    *;
}

-keep @androidx.room.Database class com.adskipper.app.** {
    *;
}

-keep @androidx.room.Entity class com.adskipper.app.** {
    *;
}

-keep @androidx.room.DatabaseView class com.adskipper.app.** {
    *;
}

-keep @androidx.room.Dao interface com.adskipper.app.** {
    *;
}

-keep @androidx.room.Dao class com.adskipper.app.** {
    *;
}

-keepclassmembers class com.adskipper.app.** {
    @androidx.room.TypeConverter <methods>;
}

# ------------------------------------------------------------
# Core engine contracts
# ------------------------------------------------------------

-keep,allowoptimization class com.adskipper.app.engine.ScreenBounds {
    *;
}

-keep,allowoptimization class com.adskipper.app.engine.UiNodeSnapshot {
    *;
}

-keep,allowoptimization class com.adskipper.app.engine.SkipRuleSpec {
    *;
}

-keep,allowoptimization class com.adskipper.app.engine.AppSkipPolicy {
    *;
}

-keep,allowoptimization class com.adskipper.app.engine.SkipCandidate {
    *;
}

-keep,allowoptimization class com.adskipper.app.engine.WindowScanInput {
    *;
}

-keep,allowoptimization interface com.adskipper.app.engine.SkipDecision {
    *;
}

-keep,allowoptimization class com.adskipper.app.engine.SkipDecision$* {
    *;
}

# ------------------------------------------------------------
# Stable enum names for persisted rule and action types
# ------------------------------------------------------------

-keep,allowoptimization enum com.adskipper.app.engine.RuleType {
    *;
}

-keep,allowoptimization enum com.adskipper.app.engine.SkipActionType {
    *;
}

-keepclassmembers enum com.adskipper.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ------------------------------------------------------------
# Data model member names
# ------------------------------------------------------------

-keepclassmembers,allowoptimization class com.adskipper.app.data.model.** {
    <fields>;
    public <init>(...);
}

-keepclassmembers,allowoptimization class com.adskipper.app.data.local.entity.** {
    <fields>;
    public <init>(...);
}

# ------------------------------------------------------------
# Android Parcelable implementations
# ------------------------------------------------------------

-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}
