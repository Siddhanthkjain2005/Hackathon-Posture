# Proguard rules for FitSense Rehab Coach

# Keep all classes in the inference package (JNI Bridge) intact to prevent JNI crashes
-keep class com.fitsense.rehabcoach.inference.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep database entities and DAO classes intact for Room reflection
-keep class com.fitsense.rehabcoach.data.db.entities.** { *; }
-keep class com.fitsense.rehabcoach.data.db.dao.** { *; }
-keep class com.fitsense.rehabcoach.domain.models.** { *; }

# Allow logging in release build
-dontwarn android.util.**
