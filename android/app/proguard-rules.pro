# FlowMessage ProGuard / R8 keep rules (full treeshaking enabled)

# kotlinx.serialization's consumer rules keep runtime model serializer lookup.
# Keep Navigation's typed routes, which are also read through class tokens.
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class com.flowmessage.ui.navigation.Route** { *; }

# Strip verbose & debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# StartupProfiler's timers and counters only feed developer trace logging.
-assumenosideeffects class com.flowmessage.util.StartupProfiler {
    void markProcessStart();
    void log*(...);
}
