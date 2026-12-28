# Rules for R8, the tool that leaves unused code out of the release build.

# Keep the real names of classes and functions, so that a crash report can be read as it is. The code is
# public anyway, so hiding names would gain nothing.
-dontobfuscate

# Saves store the entries of these lists by name (see Saving.kt in the engine).
-keepclassmembers enum io.github.lionblaze55.slipstick.** { *; }
