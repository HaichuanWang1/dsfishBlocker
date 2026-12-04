# 第三方声明

## dafeiyu-cleaner

本项目的评分规则（昵称特征、正文特征、批内信号、阈值与保护思路）移植自：

- https://github.com/liyupi/dafeiyu-cleaner
- MIT License, Copyright (c) 2026 大肥鱼消除计划 contributors

原项目的 `detector.js` 采用 MIT 许可；本项目在其基础上做了 Android 端适配：
去掉拿不到的签名字段与头像像素分析，增加批内复述/点名信号与删除率上限。

## 鱼八股词表

`p5–p8` 的短语与 `Yubagu.kt` 的评分信号参考了以下社区公开整理：

- https://github.com/ericenyan/dsh-yubagu（MIT）：hard / soft / shape 三档词表
- https://github.com/Spaceswalker/SmallWhale：`astrbot/persona/banned-phrases.md` 禁句清单
- https://github.com/Nozzi2455/fishtalk：`lib/blacklist.js` 内置黑名单
- https://github.com/taxueseek/plainspoken-writing：DeepSeek 文风句式整理

本项目只取其中字面稀有的 hard 档短语，并做了评论区适配（吐槽保护、长度门槛、封顶评分），未复制上述项目的代码。

## 参考（仅阅读，未复制代码）

- Bilibili_Innocent_Lab（GPL-3.0）：Android 端 protobuf 评论链路的公开行为参考
- DeepSieve（MIT 系）：接口层先删条目的思路
- BiliRoaming：B 站客户端网络层与类名的历史资料
