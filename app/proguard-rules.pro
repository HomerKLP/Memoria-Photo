# App-specific R8 rules. Library rules ship in their AARs.

# Saved by name in prefs ("mode"); R8 renames the enum fields and their names.
-keepclassmembers enum app.memoria.ui.common.ThemeMode { *; }

# Step names go to the index log; keep them readable.
-keepclassmembernames enum app.memoria.ml.Step { *; }

# liblitert_jni.so looks these classes up by name on native calls and failures.
-keep class com.google.ai.edge.litert.LiteRtException { *; }
-keep class com.google.ai.edge.litert.Status { *; }
-keep class com.google.ai.edge.litert.TensorBufferRequirements { *; }
-keep class com.google.ai.edge.litert.TensorType { *; }
-keep class com.google.ai.edge.litert.TensorType$ElementType { *; }
-keep class com.google.ai.edge.litert.TensorType$Layout { *; }
