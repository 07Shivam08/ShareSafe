# Project-specific R8 rules. Hilt, Room, Compose and ML Kit ship their own consumer rules.
# Add rules here only when a release build fails or crashes and the cause is confirmed.

# ML Kit finds its parts (text, face, barcode, entity, common) through firebase-components, which
# creates each *Registrar by reflection with its no-arg constructor. R8 removed those constructors,
# so in release builds every ML Kit client failed ("Could not instantiate ...Registrar", then an NPE
# on first use). Confirmed on a Realme RMX3998 release build. Keep them.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
