# WidgetRemote has no reflection or serialization: components are found through the manifest, which R8 keeps.
# Keep line numbers so crash reports stay readable, but hide the source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip Log.v/d/i calls from release builds (warnings and errors stay).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
