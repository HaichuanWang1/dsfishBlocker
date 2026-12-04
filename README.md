# 大肥鱼净化器（dsfishBlocker）

LSPosed 模块：在 B 站评论交给界面之前，把「大肥鱼」AI 评论摘掉。
支持国内版 `tv.danmaku.bili` 与国际版 `com.bilibili.app.in`。

## 两套过滤引擎（可单独/同时启用）

1. **规则过滤**：关键词或正则，匹配昵称 / 正文 / @对象 / UID；内置 4 组预设，可加自定义规则与例外。
2. **评分判定**：直判（昵称身份词、昵称含鱼鲸+@、@ 了已知鱼）+ 加权评分（昵称/等级/正文/批内刷屏/复述/被点名）+ 保护规则 + 删除率上限。

固定顺序：白名单 → 手动黑名单 → 例外 → 规则 → 直判 → 评分 → 删除率上限。

## 两个构建变体

| 变体 | 入口 | 适用 |
|---|---|---|
| `hybrid` | `META-INF/xposed/*` + `assets/xposed_init` | LSPosed 2.x / API 101+；旧框架自动回落 |
| `legacy` | 仅 `assets/xposed_init`（经典 API 82） | LSPosed 1.x / API 100 及以下 |

> LSPosed 读模块时优先看 `java_init.list`；只要它存在就按「现代模块」处理。
> 所以在只支持 API 100 的框架上，hybrid 包会被拒绝，必须用 `legacy` 包。

## 构建

```bash
# 现代（API 101/102）
./gradlew :app:assembleHybridDebug

# 旧框架（API 82）
./gradlew :app:assembleLegacyDebug
```

产物：

- `app/build/outputs/apk/hybrid/debug/app-hybrid-debug.apk`
- `app/build/outputs/apk/legacy/debug/app-legacy-debug.apk`

`local.properties` 里的 `sdk.dir` 指向本机 Android SDK。

## 安装与启用

1. 安装对应变体的 APK。
2. LSPosed 管理器 → 模块 → 大肥鱼净化器 → 启用模块。
3. 作用域勾选 `tv.danmaku.bili` 与 `com.bilibili.app.in`。
4. 强制停止 B 站后重新打开。

## 当前默认配置

- 预设：仅 `P1 大肥鱼身份词`
- 直判：FP1 / FP2 / FP3 开，FP4（任意 @ 即删）关
- 评分阈值：60
- 保护：Lv5+、官方认证、UP 主、置顶评论
- 自定义规则：空

## 日志

统一前缀 `DSFish`，通过 logcat 查看：

```bash
adb logcat -d | grep DSFish
```

关键行：

- `加载 <包名> / xposed-82`：模块进入目标进程
- `hook ReplyInfo.getRepliesList()`：旧链路挂上
- `hook GrpcEngine.a(...)`：新链路挂上
- `batch <来源> n -> m`：一批评论过滤前后的条数
- `drop#... <- RULE/FASTPATH/SCORE`：具体删除原因

## 已知限制

- `Member` 没有签名、钩子里拿不到头像像素，这两类特征暂不参与评分。
- 置顶评论默认保留；删除后不调整「共 N 条」计数。
- 规则/设置修改后需重启 B 站生效。
- 仅本地隐藏，不举报、不拉黑、不调用任何写接口。

## 第三方

评分规则移植自 [dafeiyu-cleaner](https://github.com/liyupi/dafeiyu-cleaner)（MIT），见 `THIRD_PARTY_NOTICES.md`。
