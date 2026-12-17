# App-specific R8 rules. Library rules ship in their AARs.

# Saved by name in prefs ("mode"); R8 renames the enum fields and their names.
-keepclassmembers enum app.memoria.ThemeMode { *; }

# Step names go to the index log; keep them readable.
-keepclassmembernames enum app.memoria.Step { *; }
