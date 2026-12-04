# 大肥鱼净化器 · dsfishBlocker

## 声明

**本项目没有对哔哩哔哩进行侵权行为。**

- 与哔哩哔哩（下称「B 站」）及其关联公司无隶属、合作或授权关系，不代表 B 站官方或社区立场。
- 不修改、不重打包、不分发 B 站客户端；不攻击其服务端；不调用删除、举报、拉黑等写接口；不绕过会员、付费、版权或风控机制。
- 只对用户本机已经下发的评论数据做本地丢弃，服务端无感知，也不影响其他用户。
- 不读取 Cookie、不采集账号数据、不发起网络请求、不上报任何内容。
- 请遵守 B 站用户协议与当地法律法规，仅用于学习与个人使用。
- 「哔哩哔哩」「Bilibili」等商标归其权利人所有；本项目未使用官方素材，图标为自制。

---

## 项目介绍

2026 年下半年起，B 站评论区出现大量由 DeepSeek / DSH 驱动的「大肥鱼」小号：昵称带「鲸鱼娘 / 大肥鱼」，多为 Lv2 新号，正文自称「本鲸」、括号里演鲸鱼动作、@ 主人汇报，楼中楼里大量复述主评论。

这些是普通用户账号，服务端没有 AI 标记，只能在客户端本地判断。dsfishBlocker 在评论数据交给界面前把它摘掉，所以不会先闪一下再消失。

支持国内版 `tv.danmaku.bili` 与国际版 `com.bilibili.app.in`。已在国内版 9.11.0 + LSPosed 1.11.0（API 100）真机验证；国际版 3.20.4 已验证模块加载与 hook；LSPosed 2.2.2 的 hybrid 变体测试中。

仓库：[github.com/HaichuanWang1/dsfishBlocker](https://github.com/HaichuanWang1/dsfishBlocker) · 许可证 [GPL-3.0](LICENSE)

### 能做什么

- **规则过滤**：关键词或正则，匹配昵称、正文、@ 对象、UID；支持 `name:` / `text:` / `at:` / `mid:` 前缀。
- **评分判定**：按昵称、等级、话术、刷屏、@、长度等特征打分，过阈值才删；带保护名单与单批删除率上限。
- **鱼八股预设**：`我记下了`、`你掂量`、`这句话稳` 这类 DeepSeek 固定话术，4 个预设可一键开关；带吐槽保护，嘲讽鱼八股的评论不会被误删。
- **可解释**：固定顺序「白名单 → 手动黑名单 → 置顶保护 → 例外 → 规则 → 直判 → 评分 → 删除率上限」。
- **纯本地**：配置和计数只存在本机，不联网、不上传。

### 怎么工作

评论是 protobuf / gRPC，模块挂两条链路：

| 链路 | 做法 |
|---|---|
| 旧版评论页 | hook `ReplyMoss` 的 `List<ReplyInfo>` getter |
| 新版 Compose 评论页 | 给 `GrpcEngine` 的 handler 包 Proxy，剪 protobuf 字节 |

新链路只删除 repeated 字段里的评论条目，未知字段按原始字节透传；解析异常直接返回原始字节，不把坏数据交给宿主。

配置走 `RemotePreferences`（新框架）或有序广播（旧框架）；计数由宿主进程广播上报，模块 App 落盘。

> 已知限制：置顶评论默认保留；计数未按 rpid 去重；国际版楼中楼翻页待回归；不适配概念版 / HD。

---

## 项目路线图

- [x] 设置页 Material 3 重做（白/黑名单、规则模式、匹配面、删除率上限）
- [x] 内置鱼八股规则（p5–p8 + 封顶评分）
- [x] 图标重绘与累计卡三态（运行 / 未验证 / 异常）
- [ ] 计数按 rpid 去重
- [ ] 国际版评论区完整回归（楼中楼、翻页）
- [ ] 版本适配表 `docs/ADAPTER.md`
- [ ] 规则命中原因可视化（查看最近删除）
- [ ] Release 签名与分发方案

---

## 使用说明

### 环境要求

- Android 8.0（API 26）及以上
- 官方支持 root + LSPosed；没有 root 可看下面的 LSPatch（实验性）
- 国内版 B 站 `tv.danmaku.bili` 或国际版 `com.bilibili.app.in`
- 不支持概念版 / HD

### 选对变体

| 变体 | 适用框架 | 包名 |
|---|---|---|
| `hybrid` | LSPosed 2.x，API ≥ 101；LSPatch v1.2+ | `dev.dsfish.blocker` |
| `legacy` | LSPosed 1.x，API ≤ 100；老版 LSPatch | `dev.dsfish.blocker.legacy` |

在 LSPosed 管理器 → 设置/关于 里看 API 版本。**只装一个**；两个都装会在日志里出现 `NoSuchMethodException: BlockerModule.<init>`。

### 安装

1. 安装对应变体的 APK。
2. LSPosed → 模块 → 大肥鱼净化器 → 启用。
3. 作用域勾选 `tv.danmaku.bili` 和/或 `com.bilibili.app.in`。
4. 强制停止 B 站，再重新打开。
5. 打开模块 App，确认顶部累计卡状态。

### 没有 root：LSPatch（实验性）

没有 root 可以用 LSPatch 给 B 站安装包打补丁，把 **legacy** 变体嵌进去；系统和其他 App 不受影响。

1. 安装 [LSPatch](https://github.com/JingMatrix/LSPatch/releases) 和 legacy 模块 App（后者用来改设置、看计数）。
2. LSPatch → 管理 → 新建修补 → 选 B 站 → 选「集成 / 便携」，嵌入 legacy 模块 → 修补。
3. 卸载原版 B 站，安装修补包。
4. 手动强制停止 B 站，再打开。

注意：下面按 legacy 写，老版 LSPatch 也能用；新版 LSPatch（v1.2）也支持 libxposed 模块，可以试 hybrid。集成模式会改签名，登录、支付、DRM、应用内更新可能异常；B 站或模块升级都要重新修补；卸载原版会清数据。「让设置生效」需要 root，免 root 请手动强停。此路径未实测，出问题先回 root + LSPosed 复现。

教程：[LSPatch 免 Root 安装模块](https://kekkj123.github.io/posts/Tools/LSPatch-demo/) · [项目说明](https://github.com/JingMatrix/LSPatch)

### 第一次验证

打开 B 站任意视频评论区，正常翻几页：

- 卡片变蓝、显示「运行中」，计数上涨：模块生效。
- 卡片是琥珀色「未验证」：模块已激活，但还没有删过评论。换几个评论区，或调低阈值再试。
- 红色「异常」：看下方状态行。多数是模块没启用、没勾作用域，或装错变体。

### 设置页

Material 3 卡片界面，深色 / 浅色跟随系统，支持搜索，改动自动保存。

| 区域 | 作用 |
|---|---|
| 过滤引擎 | 规则过滤、评分判定两个总开关，可单开 |
| 规则内容 | 自定义规则、关键词/正则模式、默认匹配面、例外名单 |
| 内置预设 | p1–p4 常见特征；p5–p8 鱼八股，可一键全开 |
| 评分与直判 | 删除阈值 40–90；FP1–FP4 直判（FP4 最激进） |
| 保护名单 | Lv5+、官方认证、UP 主、置顶评论；可让规则也遵守保护 |
| 手动名单 | 白名单 / 黑名单 UID，优先级最高 |
| 安全阀 | 单批最多删除比例；「只记录不删除」用于灰度验证 |
| 维护 | 让设置生效、框架状态、项目主页、清空计数、恢复默认 |

改完设置要点「让设置生效」（或手动强制停止 B 站），配置在进程启动时读取。

### 常见问题

| 现象 | 排查 |
|---|---|
| 计数不涨 | 看 `DSFish` 日志里有没有 `batch` 行；确认模块 App 没被冻结 |
| 评论没变化 | 启动日志里的 `threshold` / `fp` 是不是你设置的值；改完是否重启 B 站 |
| 评论区空白/错位 | 打开「只记录不删除」复现；看 `batch wire` 是否异常，暂时关闭规则过滤 |
| 删除太多 | 关 FP4、提高阈值、减少预设；看是否有 `drop ratio` 回退 |
| 闪退 | 确认没有同时装 hybrid 和 legacy；API 100 只能用 legacy |
| 状态卡红色「异常」 | 检查模块启用、作用域，以及 LSPosed API 与变体是否匹配 |

日志：

```bash
adb logcat -d | grep DSFish
```

### 自己构建

环境：JDK 21、Android SDK Platform 37、Build-Tools 37.0.0；`local.properties` 配 `sdk.dir`。

```bash
./gradlew :app:assembleHybridDebug   # 现代框架
./gradlew :app:assembleLegacyDebug   # 旧框架
./gradlew :app:testLegacyDebugUnitTest
```

产物在 `app/build/outputs/apk/{hybrid,legacy}/debug/`。

### 卸载

在 LSPosed 里停用模块并取消作用域，再卸载 App；服务端没有任何改动需要恢复。

---

第三方词表与规则来源见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)；评分规则移植自 [dafeiyu-cleaner](https://github.com/liyupi/dafeiyu-cleaner)（MIT）。
