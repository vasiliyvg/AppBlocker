# Keep all classes in the app package (data classes, enums used via reflection)
-keepclassmembers class com.example.appblocker.** { *; }

# Keep the BlockedAppsRepository and PinManager so their SharedPreferences keys
# are never obfuscated between app updates
-keep class com.example.appblocker.data.** { *; }
