-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class com.zephyrus.controller.nativecore.** { *; }
-keepclassmembers class com.zephyrus.controller.deck.DeckManager$RawCard { *; }
-keepclassmembers class com.zephyrus.controller.deck.DeckManager$CardInfo { *; }
-keepclassmembers class com.zephyrus.controller.detection.** { *; }

# Preserve generic type signatures for Gson TypeToken deserialization
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
