# AGENTS.md

## 项目

dsfishBlocker：LSPosed 模块，在 B 站评论数据层过滤「大肥鱼」AI 评论。

- 目标包：国内版 `tv.danmaku.bili`、国际版 `com.bilibili.app.in`
- 双引擎：关键词/正则过滤（A）+ 评分判定（B），可单独或同时启用
- 双框架：`hybrid`（libxposed API 101/102）/ `legacy`（经典 API 82）
- 双链路：Java protobuf getter（旧）/ gRPC 字节剪枝（新）

目录：

- `app/src/main/java/dev/dsfish/blocker/core/`：纯 Kotlin 引擎、管线、wire 剪枝，**不依赖 Android/Xposed**
- `app/src/main/java/dev/dsfish/blocker/xposed/`：HookApi 抽象、双入口、两条链路钩子、配置读取
- `app/src/main/java/dev/dsfish/blocker/ui/`：设置页与 RemotePreferences 双写
- `app/src/test/`：JVM 单测（规则、评分、管线、protobuf 剪枝）

## 约定

- 改动前先阅读相关模块
- `core/` 不 import 任何 Xposed / Android 类，保证 `testDebugUnitTest` 可跑
- 新增判定规则先补单测，再进 `FishRules` / `BuiltinPresets`
- 宿主类名一律按结构/签名定位，不硬编码；定位失败必须静默放行，不抛给宿主
- 任何钩子回调都要 try/catch，异常只记日志
- 涉及手机点击/浏览的测试由用户操作，不要用 adb 代替
- 提交前跑 `./gradlew :app:testLegacyDebugUnitTest`（或 `:app:testHybridDebugUnitTest`）
