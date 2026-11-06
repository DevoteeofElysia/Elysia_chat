# 爱莉希雅 · 陪伴（DevoteeofElysia）

一个只给自己用的 Android AI 陪伴应用：接入 DeepSeek API，以《崩坏3》爱莉希雅的同人二创人设，提供轻量到中度的日常陪伴。

## 同人作品声明

- 本项目是**非官方、非商业的同人作品**，与米哈游（miHoYo）无任何关联。
- 角色「爱莉希雅」及相关美术素材版权归米哈游所有；本仓库中的角色图片仅用于个人学习与自用，不构成任何授权。
- 本项目**不包含** Live2D 模型文件。
- 本项目**不包含**任何 API Key，使用时需自行填写。
- 若版权方认为不妥，请联系删除。

## 功能

- **聊天**：SSE 流式输出、停止生成、失败重试、错误分流（401/402/429/5xx）、2–4 条短消息分气泡、表情包（日上限 5 张）
- **记忆**：原始消息 7 天 TTL；60 分钟窗口摘要；事实抽取与冲突覆盖；SQLite LIKE + 时间衰减检索；记忆页可编辑/删除/清空
- **情绪日记**：每天一条自动打标（可编辑），支持手动新建、按日期列表 + 文本搜索
- **主动通知**：07:30 早安 / 22:30 晚安 / 7 天未联系召回；每日上限 2 次；免打扰 23:00–06:00；锁屏隐藏正文
- **自定义提醒**：一天多个时间点、一次性/每天/每周，每条可选「消息」（微信式横幅）或「闹铃」（全屏 + 30 秒响铃）
- **备份**：口令加密（PBKDF2 + AES-256-GCM）的 .zip 加密包，含事实/摘要/向量/日记/提醒/设置，不含原始聊天和 Key；恢复前自动快照
- **费用**：按官方忙闲时价目表实时折算，日预算 ¥3（默认），到额停发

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

## 隐私

- API Key 通过 Android Keystore（AES-256-GCM）加密保存在本机，不写日志、不参与备份、不进 Git。
- 应用不收集、不上传任何数据；除 DeepSeek API 请求外无其他网络访问。
- 备份文件为本地加密包，不含原始聊天记录与 API Key。

## 目录

```
app/                     Android 模块
 ├─ data/db/              Room 实体与 DAO（8 张表 + reminder）
 ├─ data/remote/          DeepSeek 客户端、SSE、价目表
 ├─ data/memory/          窗口、摘要、事实、日记、提示词注入
 ├─ data/backup/          加密备份与恢复
 ├─ notify/               通知渠道、横幅、闹铃页
 ├─ reminder/             提醒调度与文案
 ├─ work/                 早/晚/召回 WorkManager
 └─ ui/                   聊天 / 记忆 / 日记 / 提醒 / 开销 / 设置 / 引导
design/                   素材源文件、Q版留档（v2 桌宠用）
```

## License

MIT
