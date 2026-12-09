# 爱莉希雅 · 陪伴（DevoteeofElysia）

一个只给自己用的 Android AI 陪伴应用：直连 DeepSeek API 与本地 GPT-SoVITS 语音服务，以《崩坏3》爱莉希雅的同人二创人设，提供轻量到中度的日常陪伴。

## 同人作品声明

- 本项目是**非官方、非商业的同人作品**，与米哈游（miHoYo）无任何关联。
- 角色「爱莉希雅」及相关美术素材版权归米哈游所有；本仓库中的角色图片仅用于个人学习与自用，不构成任何授权。
- 本项目**不包含** Live2D 模型文件。
- 本项目**不包含**任何 API Key，使用时需自行填写。
- 若版权方认为不妥，请联系删除。

## 功能

- **「水晶花境 / 星海真我」主题 UI**：支持日间「晨曦花境」与夜间「星海真我」双主题，聊天气泡采用虹彩描边与渐变区分，包含光环头像、流式水晶菱形呼吸态、欢迎页快捷话题与全屏星海闹铃页
- **聊天与人设**：SSE 流式输出、停止生成、失败重试、错误分流（401/402/429/5xx）、单气泡合并回复、表情包（日上限 5 张）；长按气泡可复制 / 重读 / 删除 / 删除并遗忘
- **记忆晶簇**：原始消息 7 天 TTL（启动时 + 每天 03:00 清理）；60 分钟窗口摘要；事实抽取与冲突覆盖；SQLite LIKE + 时间衰减检索；记忆页可编辑 / 标过期 / 删除 / 清空
- **花笺日记**：每天 22:30 自动生成一条（可编辑），支持手动新建、按日期列表 + 文本搜索
- **主动通知**：07:30 早安 / 22:30 晚安 / 7 天未联系召回；每日上限 2 次；免打扰时段可在设置里调；锁屏隐藏正文；通知权限被关时降级为应用内提醒
- **心愿提醒**：一天多个时间点、一次性 / 每天 / 每周，每条可选「消息」（横幅提示音）或「闹铃」（全屏 + 约 30 秒响铃），不占主动通知额度
- **双模式语音**：
  - **系统女声**：离线 Android TTS，按句流式朗读
  - **爱莉（局域网 GPT-SoVITS）**：边生成边按句预合成，整条回复音频就绪后文字与声音同步出现；默认使用纯净减喘三参考融合（`02A` 参数，`speed_factor = 0.97`），支持服务端 SV 声纹缓存降延迟与本地常驻守护脚本；连接失败时直接报错提醒，不静默回退
- **备份**：口令加密（PBKDF2 + AES-256-GCM）的 `.zip` 加密包，含事实 / 摘要 / 向量 / 日记 / 提醒 / 设置，不含原始聊天和 Key；恢复采用事务写入且恢复前自动保存本地快照
- **费用**：按官方忙闲时价目表实时折算，日预算 ¥3（默认），到额停发

### 删除的语义

- **删除**：删掉当前选中的聊天气泡（或对应分段），已沉淀的事实和摘要不动
- **删除并遗忘**：删气泡 + 连带删掉由这条消息抽取出的事实（事实表带 `source_message_id`）；窗口摘要是整窗压缩的，无法精确撤回，需要时去「记忆晶簇」页删对应摘要

### 本地爱莉语音服务（PC 侧）

- 语音服务目录：`E:\GPT-SoVITS\v2pp`（`elysia.yaml`），守护与自启脚本位于 `E:\GPT-SoVITS\service\`（`start_voice_silent.vbs` / `stop_voice.ps1` / `install_autostart.ps1`）
- 手机通过 USB 映射端口：`adb reverse tcp:9880 tcp:9880`，App 内地址保持 `http://127.0.0.1:9880`

## 技术栈

Kotlin + Jetpack Compose · Room · DataStore · OkHttp(SSE) · WorkManager
minSdk 34 / targetSdk 36 / compileSdk 37 · 直连 `https://api.deepseek.com`，无自建云端后端

## 构建

前置：JDK 21、Android SDK Platform 37、Build-Tools 37.0.0、Gradle 9.8.2。

```bash
gradle assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

### Release

在项目根目录放 `keystore.properties`：

```properties
storeFile=keystore/elysia-release.jks
storePassword=你的密码
keyAlias=elysia
keyPassword=你的密码
```

```bash
gradle assembleRelease testDebugUnitTest
```

产物：`app/build/outputs/apk/release/app-release.apk`（已签名）。
keystore 和 `keystore.properties` 已在 `.gitignore` 里，不要提交；换机前务必备份，丢了就无法覆盖升级。

## 测试

```bash
gradle testDebugUnitTest
```

覆盖计价（忙闲时 / 缓存命中）、提醒时间计算（每天 / 每周 / 非法输入）、备份加解密（往返 / 错密码拒绝）。

## 隐私

- API Key 通过 Android Keystore（AES-256-GCM）加密保存在本机，不写日志、不参与备份、不进 Git。
- 应用不收集、不上传任何数据；除 DeepSeek API 与用户自配的局域网语音地址外无其他网络访问。
- 备份文件为本地加密包，不含原始聊天记录与 API Key。

## 目录

```
app/                     Android 模块
 ├─ data/db/              Room 实体与 DAO（9 张表）
 ├─ data/chat/            气泡拆分与重建（<msg> / <sticker:>）
 ├─ data/remote/          DeepSeek 客户端、SSE、价目表、系统提示词
 ├─ data/memory/          窗口、摘要、事实、日记、提示词注入
 ├─ data/backup/          加密备份与事务恢复
 ├─ speech/               系统 TTS 与爱莉 GPT-SoVITS 客户端
 ├─ notify/               通知渠道、横幅、闹铃页
 ├─ reminder/             提醒调度与文案
 ├─ work/                 早晚问候 / 召回 / 每日清理
 └─ ui/                   主题组件 / 聊天 / 记忆 / 日记 / 提醒 / 开销 / 设置 / 引导
design/                   素材源文件、Q版留档（v2 桌宠用）
```

## License

MIT
