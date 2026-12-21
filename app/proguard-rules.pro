# Preserve source/line information for useful release crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep runtime annotations and generic signatures used by Android libraries.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
