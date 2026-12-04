# libxposed 官方要求
-dontwarn io.github.libxposed.annotation.**
-adaptresourcefilecontents META-INF/xposed/java_init.list
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}

# 旧版入口不能混淆：assets/xposed_init 里写的是原始类名
-keep class dev.dsfish.blocker.legacy.LegacyEntry { *; }
-keep class dev.dsfish.blocker.modern.BlockerModule { *; }

# 反射访问宿主类，保留注解与泛型签名
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
