# Android starts these two classes by manifest name. All other app types are
# reachable by ordinary Java calls, including the framework callback overrides.
-keep,allowoptimization class com.dsh.screenfilter.MainActivity { public <init>(); }
-keep,allowoptimization class com.dsh.screenfilter.FilterService { public <init>(); }
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute ScreenFilter
