# 爱莉希雅 · 陪伴（DevoteeofElysia）

一个只给自己用的 Android AI 陪伴应用：接入 DeepSeek API，以《崩坏3》爱莉希雅的同人二创人设，提供轻量到中度的日常陪伴。

## 同人作品声明

- 本项目是**非官方、非商业的同人作品**，与米哈游（miHoYo）无任何关联。
- 角色「爱莉希雅」及相关美术素材版权归米哈游所有；本仓库中的角色图片仅用于个人学习与自用，不构成任何授权。
- 本项目**不包含** Live2D 模型文件。
- 本项目**不包含**任何 API Key，使用时需自行填写。
- 若版权方认为不妥，请联系删除。

## 功能

- **聊天**：SSE 流式输出、停止生成、失败重试、错误分流（401/402/429/5xx）、1–3 条短消息分气泡、表情包（日上限 5 张）；长按气泡可复制 / 删除 / 删除并遗忘
- **记忆**：原始消息 7 天 TTL（启动时 + 每天 03:00 清理）；60 分钟窗口摘要；事实抽取与冲突覆盖；SQLite LIKE + 时间衰减检索；记忆页可编辑 / 删除 / 清空，并显示向量索引状态
- **情绪日记**：每天 22:30 自动生成一条（可编辑），支持手动新建、按日期列表 + 文本搜索
- **主动通知**：07:30 早安 / 22:30 晚安 / 7 天未联系召回；每日上限 2 次；免打扰时段可在设置里调；锁屏隐藏正文；通知权限被关时降级为应用内提醒
- **自定义提醒**：一天多个时间点、一次性 / 每天 / 每周，每条可选「消息」（微信式横幅）或「闹铃」（全屏 + 30 秒响铃），不占主动通知额度
- **语音**：自动朗读开关（打开后她边说边读，流式按句送进系统 TTS，离线、不花 API 钱）；长按气泡可重读。系统 TTS 只有通用女声，调了音调和语速，但不是角色原声——要还原音色需要外接语音克隆服务
- **备份**：口令加密（PBKDF2 + AES-256-GCM）的 .zip 加密包，含事实 / 摘要 / 向量 / 日记 / 提醒 / 设置，不含原始聊天和 Key；恢复前自动快照
- **费用**：按官方忙闲时价目表实时折算，日预算 ¥3（默认），到额停发

### 删除的语义

- **删除**：只删聊天气泡本身，已沉淀的事实和摘要不动
- **删除并遗忘**：删气泡 + 删掉由这条消息抽取出的事实（事实表带 `source_message_id`）；窗口摘要是整窗压缩的，无法精确撤回，需要时去记忆页删对应摘要

## 技术栈

Kotlin + Jetpack Compose · Room · DataStore · OkHttp(SSE) · WorkManager
minSdk 34 / targetSdk 36 / compileSdk 37 · 直连 `https://api.deepseek.com`，无自建后端、无代理

## 构建

前置：JDK 21、Android SDK Platform 37、Build-Tools 37.0.0。

```bash
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

> 首次构建需要联网拉 Gradle 依赖（约数百 MB）。国内网络下给 `settings.gradle.kts` 加阿里云镜像会快很多。

### Release

在项目根目录放 `keystore.properties`：

```properties
storeFile=keystore/elysia-release.jks
storePassword=你的密码
keyAlias=elysia
keyPassword=你的密码
```

```bash
./gradlew assembleRelease testDebugUnitTest
```

产物：`app/build/outputs/apk/release/app-release.apk`（已签名）。
keystore 和 `keystore.properties` 已在 `.gitignore` 里，不要提交；换机前务必备份，丢了就无法覆盖升级。

## 测试

```bash
./gradlew testDebugUnitTest
```

覆盖计价（忙闲时 / 缓存命中）、提醒时间计算（每天 / 每周 / 非法输入）、备份加解密（往返 / 错密码拒绝）。

## 隐私

- API Key 通过 Android Keystore（AES-256-GCM）加密保存在本机，不写日志、不参与备份、不进 Git。
- 应用不收集、不上传任何数据；除 DeepSeek API 请求外无其他网络访问。
- 备份文件为本地加密包，不含原始聊天记录与 API Key。

## 目录

```
app/                     Android 模块
 ├─ data/db/              Room 实体与 DAO（8 张表 + reminder）
 ├─ data/chat/            气泡拆分与重建（<msg> / <sticker:>）
 ├─ data/remote/          DeepSeek 客户端、SSE、价目表、系统提示词
 ├─ data/memory/          窗口、摘要、事实、日记、提示词注入
 ├─ data/backup/          加密备份与恢复
 ├─ notify/               通知渠道、横幅、闹铃页
 ├─ reminder/             提醒调度与文案
 ├─ work/                 早晚问候 / 召回 / 每日清理
 └─ ui/                   聊天 / 记忆 / 日记 / 提醒 / 开销 / 设置 / 引导
design/                   素材源文件、Q版留档（v2 桌宠用）
```

## License

MIT
