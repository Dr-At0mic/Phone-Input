# R8 rules for the Android release build. Most code needs none: activities, services and receivers are
# kept through the manifest, and libraries ship their own consumer rules.

# Concentus (Opus codec) is plain Java with no reflection; silence warnings about JDK-only references.
-dontwarn org.concentus.**

# Keep line numbers in crash stack traces (Play deobfuscates them with the uploaded mapping file).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The phone-screen server is started by the desktop with app_process (adb shell), not by Android:
# keep its entry point and the protocol classes it uses under their real names.
-keep class app.phoneinput.android.screen.ScreenServer { public static void main(java.lang.String[]); }
