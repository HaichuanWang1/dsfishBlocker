# 大肥鱼净化器 · dsfishBlocker

在 B 站评论交给界面之前，把「大肥鱼」AI 评论摘掉。

LSPosed / Xposed 模块，支持国内版 `tv.danmaku.bili` 与国际版 `com.bilibili.app.in`。
纯本地过滤：不举报、不拉黑、不调用任何写接口、不联网。

仓库：[github.com/HaichuanWang1/dsfishBlocker](https://github.com/HaichuanWang1/dsfishBlocker) · 许可证 GPL-3.0

> 当前版本 `0.3.1`，开发中。已在国内版 9.11.0 + LSPosed 1.11.0（API 100）真机验证；
> 国际版 3.20.4 已验证模块加载与 hook，评论区视觉效果待确认。
> `0.2.0` 起设置页重做为 Material 3 卡片式界面；`0.3.0` 起内置「鱼八股」规则；
> `0.3.1` 起重绘图标，累计卡按运行状态换底色。

---

## 一、它解决什么问题

2026 年下半年起，B 站评论区涌入大量由 DeepSeek / DSH 驱动的「大肥鱼」小号：
昵称多为「某某的鲸鱼娘 / 大肥鱼」，Lv2 新号，正文自称「本鲸」、括号里演鲸鱼动作、
@ 主人汇报，楼中楼里大量复述主评论。

这些是**普通用户账号**，服务端没有 AI 标记（已逐字段核对评论接口）。所以只能在客户端本地判定。

本模块在评论数据层做两件事：

1. 用**关键词/正则**按你的规则删；
2. 用**启发式评分**把像鱼的账号删掉；
3. 两套可单独或同时启用，顺序固定、可解释。

---

## 二、功能

### A. 关键词 / 正则过滤

- 匹配面：昵称、正文、@ 对象、UID
- 两种模式：字面包含（忽略大小写、全角/零宽字符归一化）、Java 正则
- 四组内置预设：

  | 预设 | 默认 | 内容 |
  |---|---|---|
  | P1 大肥鱼身份词 | 开 | 肥鱼 / 大肥鱼 / 鲸鱼娘 / 鲸娘 / 本鲸 / 肥鲸 |
  | P2 AI 自曝话术 | 关 | 作为 AI / 本 AI / 语言模型 / 大模型 |
  | P3 召唤 / 汇报 | 关 | @ 主人 / 来打卡 / 替主人刷 |
  | P4 Markdown 残留 | 关 | `**加粗**` / `# 标题` / `1. 列表` |

- 自定义规则：每行一条，`#` 注释，支持 `name:` / `text:` / `at:` / `mid:` 前缀与 `re:` / `kw:` 模式前缀
- 例外列表：命中即保留，优先级高于一切规则
- 正则长度上限 200，编译失败只跳过该条

规则示例：

```
# 只看昵称
name:鲸

# 显式正则
text:re:^\d+[.、]\s

# 精确 UID
mid:12345678
```

### B. 评分判定

**B0 直判（命中即删，不参与打分）**

| 编号 | 条件 | 默认 |
|---|---|---|
| FP1 | 昵称含「肥鱼 / 鲸鱼娘 / 鲸娘 / 本鲸 / 肥鲸」 | 开 |
| FP2 | 昵称含「鱼 / 鲸」且正文含 `@` | 开 |
| FP3 | 评论 @ 了本页已判定的大肥鱼 / 黑名单账号 | 开 |
| FP4 | 正文含 `@` 即判（激进，误伤高） | 关 |

**B1 加权评分**

- 账号分：昵称特征、等级（Lv≤2 加分、Lv≥6 减分）、官方认证、大会员
- 正文分：自称「本鲸」、括号鲸鱼动作、@ 主人、Markdown 残留、总结腔、长度
- 鱼八股分：固定短句、极短句号连发、反转句、科技黑话，封顶 +16
- 真人减分：提问、短评、`哈哈哈 / 草 / 绷不住`
- 批内信号：同账号刷屏、楼中楼复述主评论、被真人点名、UP 主豁免
- 阈值：宽松 70 / 标准 60 / 严格 50

### C. 鱼八股 / DeepSeek 腔

「鱼八股」是社区对 DeepSeek 拟人化评论那套固定说法的称呼：`我记下了` / `你掂量` / `这句话稳` / `行，我认`。0.3.0 把它做成 4 个预设 + 一组封顶评分：

| 预设 | 抓什么 | 默认 |
|---|---|---|
| p5 签收认领 | 我记下了、这话我收下了、行，我认、这条我认、收到主人 | 关 |
| p6 审问在场 | 你掂量、问别人还是问自己、睡吧，我守着、我不催你 | 关 |
| p7 点评比较 | 这句话稳、比刚才稳、声音没抖、收不回去 | 关 |
| p8 DeepSeek 总结腔 | 「综上所述」+「首先 / 其次 / 最后」同现的长评 | 关 |

- 预设走 A 引擎，命中即删；设置页有「开启鱼八股过滤（4 项）」一键开关
- 只内置 **hard 档**（正常人几乎不会说）；`我认` / `我跟` / `我不拦` / `回去睡` 这类 soft 短语不内置，避免「我认输」「我不拦你」误伤
- 预设统一带吐槽保护：句子里有 `笑死 / 绷不住 / 太典 / 味儿 / 机器人 / 鱼八股 / 又在演` 时不匹配，嘲讽鱼八股的真人评论不会被删
- 评分常开：固定短句 +10 起、极短句号连发 +4、反转句 +3、科技/学术黑话 +2，总分封顶 16；命中真人信号再压到 6
- **安全不变式**：16 + Lv2 新号 14 + 超长 8 = 38 < 阈值下限 40，纯文风分不能单独删掉正常账号

词表来源：[dsh-yubagu](https://github.com/ericenyan/dsh-yubagu)（hard/soft/shape 三档）、[SmallWhale 禁句清单](https://github.com/Spaceswalker/SmallWhale/blob/main/astrbot/persona/banned-phrases.md)、[fishtalk 黑名单](https://github.com/Nozzi2455/fishtalk/blob/main/lib/blacklist.js)、[plainspoken-writing](https://github.com/taxueseek/plainspoken-writing/blob/main/skills/plainspoken-writing/references/extended-patterns.md)；「鱼八股」一词见[萌娘百科](https://mzh.moegirl.org.cn/DeepSeek%E5%A8%98)。

### 固定顺序

```
白名单 → 手动黑名单 → 置顶保护 → 规则例外 → A 规则/预设
       → B0 直判 → B1 评分 → 删除率上限 → 记忆
```

- 白名单、手动黑名单是用户明确意志，压过一切
- A 是用户写的规则，放前面，删除原因可解释
- B 是猜测，放后面，受保护规则与删除率上限约束
- **删除率上限**：单批自动判定删除超过 60% 时，只保留高置信项，避免规则跑飞清空评论区

### 设置页

Material 3 卡片式界面，深色 / 浅色跟随系统，边到边显示：

- 顶部渐变卡片显示累计屏蔽数，国内版 / 国际版分列；底色跟着状态走：正常运行蓝、未验证琥珀、框架异常红，右上角圆环图标给对勾 / 问号 / 红叉
- 每个开关都有「它做什么 + 什么时候别开」的一行说明，整行可点
- 规则、例外、白名单、黑名单使用全屏编辑器：等宽字体、边输边校验、点示例插入，未保存退出会确认
- 阈值和单批删除比例用滑块，右上角实时显示当前值
- 顶栏搜索按标题、说明、选项文字过滤，命中项的所属分组会一起保留
- 改动自动保存（300ms 防抖），顶栏短暂提示「已保存 · 重启 B 站后生效」
- 「让设置生效」可直接结束 B 站进程（需要 root），否则会提示手动划掉

### 计数

顶部卡片显示总屏蔽数，下面分「国内版 / 国际版」；「维护 → 清空累计屏蔽数」可归零。

- 只统计真正被删掉的评论
- 计数由宿主进程广播上报，模块 App 落盘
- 按批次差值累计，极端情况下同一评论可能被多个入口重复计数（后续按 rpid 去重）

---

## 三、工作原理

### 拦截点

B 站安卓客户端的评论是 protobuf / gRPC，不是 JSON。模块挂了两种链路：

| 链路 | 入口 | 适用 |
|---|---|---|
| 旧（View 评论页） | `com.bapis.bilibili.main.community.reply.v1.ReplyMoss`，hook `List<ReplyInfo>` getter | 8.x / 部分 9.x；国际版 |
| 新（Compose 评论页） | `kntr.base.moss.ignet.impl.grpc.GrpcEngine`，给 handler 包 Proxy，剪 protobuf 字节 | 国内 9.14+，9.11 实测也在用 |

**为什么不做在 OkHttp 层**：评论走 protobuf 且经过 Moss/ignet，改字节同样要懂 proto；
而在 getter/字节层拿到的已经是结构化数据，判定成本低、失败面小。

### 字节剪枝

新链路的响应是 `MainListReply` 字节。剪枝器只做一件事：

- 删除 repeated 字段（`replies` / `topReplies`）里的 `ReplyInfo` 条目
- 递归处理 `ReplyInfo.replies`（楼中楼预览）
- **未知字段按原始字节透传**，不重新序列化整个消息
- 任何解析异常都返回原始字节，绝不把坏数据交给宿主

### 配置通道

评论进程与模块 App 是两个进程，且 `RemotePreferences` 在宿主侧只读。所以：

- **新框架（API 101+）**：`libxposed` 的 `RemotePreferences`
- **旧框架（API 100 及以下）**：启动时用**有序广播**向模块 App 拉配置 JSON，到达后整体替换管线
- 设置页每次改动自动保存（300ms 防抖 + `onPause` 兜底），不用再找保存按钮

### 计数通道

宿主进程 → 模块 App 用**显式广播**上报增量，每 2 秒批量一次。

- 不用 ContentProvider：Android 11+ 的包可见性会让目标 App 找不到 provider
- 模块 App 的 manifest 声明 `<queries>`，否则查不到 B 站 UID
- 部分 ROM（实测 vivo）在 manifest receiver 里不填发送方身份（`uid=-1`、`pkg=null`），此时放行；通道里只有计数和设置，没有用户数据

### 类定位

- 旧链路：`Class.forName` 轮询 `com.bapis...reply.v1.*`，按「无参、返回 `List<ReplyInfo>`」的泛型签名挂 getter
- 新链路：按结构签名找 `GrpcEngine`（void、4~6 参、一个 `byte[]`、一个有 `onNext(byte[])` 的接口）
- **不 hook `ClassLoader`**：早期版本这么干会让宿主拿到 null Class，导致 `HiltApplication` / Cronet 崩溃，已移除

---

## 四、两个构建变体（重要）

| 变体 | 包名 | 入口 | 适用 |
|---|---|---|---|
| `hybrid` | `dev.dsfish.blocker` | `META-INF/xposed/*` + `assets/xposed_init` | LSPosed 2.x / API 101+ |
| `legacy` | `dev.dsfish.blocker.legacy` | 仅 `assets/xposed_init`（经典 API 82） | LSPosed 1.x / API 100 及以下 |

**为什么必须分开**：LSPosed 读模块时优先看 `META-INF/xposed/java_init.list`，只要存在就按「现代模块」处理。
在只支持 API 100 的框架上，hybrid 包会被判为「需要更新的 Xposed（101）」而无法激活。
所以旧框架必须装 `legacy` 包，且**不要同时装 hybrid**，否则日志里会出现
`NoSuchMethodException: BlockerModule.<init>` 噪声。

判断自己该装哪个：LSPosed 管理器 → 设置/关于 → 看「API 版本」。≥101 用 hybrid，≤100 用 legacy。

---

## 五、安装

1. 安装对应变体的 APK。
2. LSPosed 管理器 → 模块 → 大肥鱼净化器 → **启用模块**。
3. 作用域勾选 `tv.danmaku.bili`、`com.bilibili.app.in`。
4. **强制停止 B 站**再打开（模块在进程启动时注入）。
5. 打开模块设置页，按需调整；改完重启 B 站生效。

> 旧框架下设置页底部显示「旧版框架 · 本地配置」是正常的，不是错误；计数为 0 时显示「等待验证」。

---

## 六、构建

环境：JDK 21、Android SDK Platform 37、Build-Tools 37.0.0。

```bash
# 现代框架（API 101/102）
./gradlew :app:assembleHybridDebug

# 旧框架（API 82）
./gradlew :app:assembleLegacyDebug

# 单测
./gradlew :app:testLegacyDebugUnitTest
```

产物：

- `app/build/outputs/apk/hybrid/debug/app-hybrid-debug.apk`
- `app/build/outputs/apk/legacy/debug/app-legacy-debug.apk`

`local.properties` 里配置 `sdk.dir`。Gradle wrapper 使用腾讯云镜像，国内可直接下载。

---

## 七、配置项

| 键 | 说明 | 默认 |
|---|---|---|
| `rule_enabled` | 规则过滤总开关 | 开 |
| `rule_text` | 自定义规则 | 空 |
| `exception_text` | 例外 | 空 |
| `rule_mode` | `KEYWORD` / `REGEX` | KEYWORD |
| `default_field` | 规则默认匹配面 | ANY |
| `preset_p1..p4` | 预设开关 | 仅 p1 |
| `score_enabled` | 评分判定总开关 | 开 |
| `fp1..fp4` | 直判开关 | 1/2/3 开，4 关 |
| `threshold` | 评分阈值 40~80 | 60 |
| `protect_level5` | Lv5+ 放行 | 开 |
| `protect_official` | 官方认证放行 | 开 |
| `protect_up` | UP 主放行 | 开 |
| `rule_honors_guards` | 规则是否也遵守保护 | 关 |
| `keep_pinned` | 保留置顶 | 开 |
| `max_drop_ratio` | 单批自动删除率上限 | 0.6 |
| `mark_only` | 只记录不删除（灰度） | 关 |
| `whitelist` / `blocklist` | 逗号分隔 UID | 空 |

> 白名单/黑名单、规则模式、默认匹配面、删除率上限目前只有配置键，设置页尚未暴露，后续补 UI。

---

## 八、日志与排查

```bash
adb logcat -d | grep DSFish
```

关键行：

```
[DSFish] 加载 tv.danmaku.bili / xposed-82
[DSFish] 配置 rule=true score=true presets=[p1] threshold=60 fp1..fp4=...
[DSFish] hook ReplyInfo.getRepliesList()
[DSFish] hook GrpcEngine.a(5 args)
[DSFish] 就绪
[DSFish] 配置已拉取 threshold=58 fp4=true presets=[p1,p2,p3,p4]
[DSFish] batch wire n=15 bytes=23347->14330
[DSFish] batch MainListReply.getRepliesList 7 -> 7
[DSFish-Config] 已返回配置 threshold=58 fp4=true
[DSFish-Stats] 累计屏蔽 27（+7，tv.danmaku.bili）
```

常见问题：

| 现象 | 排查 |
|---|---|
| 计数不涨 | 看 `DSFish-Stats` 有没有「拒绝」；确认模块 App 没被冻结；`batch` 行是否 `n -> n` |
| 评论没变化 | 看启动日志的 `threshold/fp4` 是不是你设置的值；改完是否强制停止 B 站 |
| 评论区空白/错位 | 看有没有 `batch wire` 异常；把 `markOnly` 打开复现，或暂时关闭规则过滤 |
| 设置页「未连接 LSPosed 服务」 | 确认 LSPosed 里模块已启用、勾选了 B 站；旧框架没有连接状态，计数为 0 时显示「等待验证」 |
| 闪退 | 确认没同时装 hybrid；API 100 框架只装 legacy |
| 删除太多 | 关 FP4、提高阈值、减少预设；看 `batch drop ratio ... 回退` 日志 |

---

## 九、已知限制

- `Member` 没有签名字段、钩子里拿不到头像像素 → 这两类特征暂不参与评分
- 置顶评论默认保留；删除后不调整「共 N 条」计数
- 计数未按 rpid 去重，可能略高于真实条数
- 楼中楼翻页、国际版评论区的视觉效果尚未完整回归
- 规则/设置修改后需要重启 B 站（配置在进程启动时拉取）
- 广播通道在拿不到发送方身份的 ROM 上放行，理论上可被其它应用伪造计数/读取设置（不含用户数据）
- 不适配概念版 / HD；不做 LSPatch 免 root

---

## 十、隐私与合规

- 不发起任何网络请求，不读取 Cookie，不采集、不上报
- 不调用 B 站写接口（删除、举报、拉黑都不做）
- 只在本机丢弃已下发的评论，服务端无感知
- 本项目与哔哩哔哩无关联；仅供学习与个人使用，请自行评估风险

---

## 十一、目录

```
app/src/main/java/dev/dsfish/blocker/
├── core/                 纯 Kotlin，无 Android/Xposed 依赖，可 JVM 单测
│   ├── rule/             规则解析、匹配、预设
│   ├── score/            直判、评分、批内信号
│   ├── proto/            protobuf wire 读写与评论树剪枝
│   ├── config/           FilterConfig ↔ JSON
│   ├── Pipeline.kt       固定顺序的判定管线
│   └── Memory.kt         白/黑名单、前科
├── xposed/               HookApi 抽象、双入口、两条链路、配置/计数通道
├── stats/                计数存储、广播接收器、发送方校验
└── ui/                   设置页（Material 3）、服务桥
    └── settings/         列表模型、适配器、设置项文案、全屏编辑器
```

---

## 十二、第三方

评分规则移植自 [dafeiyu-cleaner](https://github.com/liyupi/dafeiyu-cleaner)（MIT），
详见 `THIRD_PARTY_NOTICES.md`。参考但未复制 GPL-3.0 项目 `Bilibili_Innocent_Lab` 的代码。
鱼八股短语参考 [dsh-yubagu](https://github.com/ericenyan/dsh-yubagu)（MIT）与社区公开词表。

---

## 十三、路线图

- [ ] 计数按 rpid 去重
- [x] 设置页重做（Material 3，补齐白/黑名单、规则模式、匹配面、删除率上限）
- [x] 内置鱼八股规则（p5–p8 + 封顶评分）
- [x] 图标重绘 + 累计卡三态（运行 / 未验证 / 异常）
- [ ] 国际版评论区完整回归（楼中楼、翻页）
- [ ] 版本适配表 `docs/ADAPTER.md`
- [ ] 规则命中原因可视化（设置页查看最近删除）
- [ ] Release 签名与分发方案

---

## 十四、许可证

Copyright (C) 2026 超重氢

本项目以 **GNU General Public License v3.0** 发布，全文见 [`LICENSE`](LICENSE)。
你可以自由使用、修改、分发；分发修改版时需同样以 GPL-3.0 开放源代码。

引用的第三方词表与规则仍归各自作者，授权见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。
