# Project R8 rules. Libraries (Room, kotlinx.serialization, Compose, AndroidX) ship their own.

# Shrink and optimize, but keep class and method names: Fit has no crash reporting, so a
# stack trace pasted into a bug report should be readable without a mapping file.
-dontobfuscate

# The Anthropic SDK (own-key Claude) brings OpenTelemetry's API, whose classes carry Google's AutoValue
# annotation: needed only when that code is compiled, never at run time.
-dontwarn com.google.auto.value.AutoValue
