# The scanner launches CaptureActivity by class name and uses decoder classes
# reflectively. Keep them in minified release builds.
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
