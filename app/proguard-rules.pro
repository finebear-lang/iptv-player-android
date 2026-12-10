# 1.35 起启用 R8（minifyEnabled true / shrinkResources true）。
#
# 不需要在这里补 keep 规则：
# - Media3 / ExoPlayer 的 AAR 自带 consumer rules，渲染器与扩展点会被自动保留
# - Gson 只用来解析 JsonObject / JsonParser，没有 POJO 反射绑定
# - 本项目没有 JNI、没有反射调用的自有类
#
# 如果以后新增了通过反射访问的类，再在这里补 -keep。
