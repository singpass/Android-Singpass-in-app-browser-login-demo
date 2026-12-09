# Huawei HMS Core Safety Detect & AppGallery Connect keep rules
-keepattributes *Annotation*
-keepattributes Exceptions
-keepattributes InnerClasses
-keepattributes Signature
-keep class com.huawei.hms.support.api.safetydetect.** { *; }
-keep class com.huawei.hms.support.api.entity.safetydetect.** { *; }
-keep class com.huawei.agconnect.** { *; }
-dontwarn com.huawei.**
