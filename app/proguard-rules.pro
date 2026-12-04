-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class com.zephyrus.controller.nativecore.** { *; }
-keep class com.zephyrus.controller.deck.DeckManager$RawCard { *; }
-keep class com.zephyrus.controller.deck.DeckManager$CardInfo { *; }
-keepclassmembers class com.zephyrus.controller.detection.** { *; }

# Preserve generic type signatures for Gson TypeToken deserialization
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Named private hooks exercised by the same-artifact release lifecycle regressions.
# Keep only these members, rather than disabling optimization for whole controllers.
-keepclassmembers class com.zephyrus.controller.accessibility.ZephyrusAccessibilityService {
    private android.os.Handler handler;
}
-keepclassmembers class com.zephyrus.controller.lifecycle.SentinelController {
    private static *** screenReceiver;
}
-keepclassmembers class com.zephyrus.controller.command.CommandRouter {
    private static android.os.Handler handler;
    private void executeLiveAccessibilityPlan(long, com.google.gson.JsonObject);
}
