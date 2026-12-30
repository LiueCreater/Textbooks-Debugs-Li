# 本期不开启混淆（release minifyEnabled false），保留默认规则即可。
# Jsoup / OkHttp 反射相关 Keep 规则在集成阶段按需补充。
-keep class org.jsoup.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
