# FileForge release rules.
# Minification is disabled for the 1.0.0 release (see ARCHITECTURE.md,
# "Known limitations"); rules below are prepared for when R8 is enabled.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
