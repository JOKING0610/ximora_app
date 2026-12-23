-keep class com.joking.jstudio_app.bridge.NodeWebBridge { *; }
-keepclassmembers class com.joking.jstudio_app.bridge.NodeWebBridge {
    public static void onNodeMessage(java.lang.String, java.lang.String);
}
-keepclasseswithmembernames class com.joking.jstudio_app.bridge.NodeWebBridge {
    native <methods>;
}

-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**

-keep class org.eclipse.jgit.** { *; }
-dontwarn org.eclipse.jgit.**
-dontwarn java.awt.**
-dontwarn javax.**
-dontwarn com.jcraft.jsch.**


-keepattributes *Annotation*, InnerClasses, RuntimeVisibleAnnotations, AnnotationDefault
-dontnote kotlinx.serialization.**
-dontwarn kotlinx.serialization.internal.ClassValueReferences

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers public class **$$serializer {
    private ** descriptor;
}

-keep class * extends androidx.room.RoomDatabase

-keep class * extends androidx.work.ListenableWorker {
    public <init>(...);
}

-keep class rikka.shizuku.** { *; }
-keep class rikka.sui.** { *; }
-keep class moe.shizuku.** { *; }


-dontwarn org.slf4j.impl.StaticLoggerBinder

-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }
-dontwarn org.bouncycastle.**

-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclassmembers class com.k2fsa.sherpa.onnx.** { native <methods>; }
-dontwarn com.k2fsa.sherpa.onnx.**
