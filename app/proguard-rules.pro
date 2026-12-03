# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ---- ScrollMeter release rules ----
# Keep line numbers for readable crash stack traces.
-keepattributes SourceFile,LineNumberTable,*Annotation*
-renamesourcefileattribute SourceFile

# Components declared in the manifest are kept automatically by AAPT, but keep the
# accessibility service and receiver explicitly so reflection-free system binding never breaks.
-keep class com.example.tracking.accessibility.ScrollMeterAccessibilityService { *; }
-keep class com.example.services.recovery.BootRecoveryReceiver { *; }
-keep class com.example.services.overlay.FloatingCounterService { *; }

# Room entities/DAOs are handled by Room's generated code; keep enum names persisted by name.
-keepclassmembers enum com.example.** { *; }
