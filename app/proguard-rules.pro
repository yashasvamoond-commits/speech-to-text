# Retrofit interfaces are accessed reflectively.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-keep class com.vanilegal.app.data.remote.** { *; }
-keepclassmembers class com.vanilegal.app.data.remote.** {
    <init>(...);
}
