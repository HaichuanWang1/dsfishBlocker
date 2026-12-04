# 第三方声明

## dafeiyu-cleaner

本项目的评分规则（昵称特征、正文特征、批内信号、阈值与保护思路）移植自：

- https://github.com/liyupi/dafeiyu-cleaner
- MIT License, Copyright (c) 2026 大肥鱼消除计划 contributors

原项目的 `detector.js` 采用 MIT 许可；本项目在其基础上做了 Android 端适配：
去掉拿不到的签名字段与头像像素分析，增加批内复述/点名信号与删除率上限。

## 参考（仅阅读，未复制代码）

- Bilibili_Innocent_Lab（GPL-3.0）：Android 端 protobuf 评论链路的公开行为参考
- DeepSieve（MIT 系）：接口层先删条目的思路
- BiliRoaming：B 站客户端网络层与类名的历史资料
