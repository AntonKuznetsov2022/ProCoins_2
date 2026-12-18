# Keep okhttp internals
-dontwarn okhttp3.**
-dontwarn okio.**

# ML Kit: внутренние классы сканера собираются фабриками по имени и держат nullable-поля,
# которые R8 оптимизирует в «всегда null». После shrink сканер падал с
# NPE `Attempt to read from field 'zzg.a' on a null object reference in zzln.b`.
# Правила библиотеки покрывают публичный API, но не эти внутренние ветки.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_vision_common.**
-dontwarn com.google.android.gms.internal.mlkit_vision_barcode.**
