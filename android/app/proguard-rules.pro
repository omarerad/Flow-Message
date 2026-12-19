# FlowMessage ProGuard / R8 keep rules (full treeshaking enabled)

# kotlinx.serialization's consumer rules keep runtime model serializer lookup.
# Keep Navigation's typed routes, which are also read through class tokens.
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class com.flowmessage.ui.navigation.Route** { *; }

# ML Kit discovers these classes by manifest name and calls their constructors
# reflectively. R8 full mode can remove the constructors even if the names survive.
-keep class com.google.mlkit.** implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}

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
-keep class com.k2fsa.sherpa.onnx.** { *; }
