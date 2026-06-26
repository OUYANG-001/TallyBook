# TallyBook（记账本）

Android 个人记账应用：本地 Room 存储、Supabase 云端同步、语音/拍照 AI 记账、预算与异常消费预警。

## 功能概览

- 收支记账（手动 / 语音 / 小票 OCR + AI）
- 首页 / 账单统计图表
- 分类与预算管理
- 账单 Excel 导入导出
- **智能记账**：定时记账（AlarmManager + 广播）与通知监听自动记账
- **通知栏看板**：前台 Service 常驻展示今日收支与剩余预算
- 云端同步（账单、分类、预算、用户资料）
- 异常消费多层预警（Element Plus 风格弹窗 + 系统通知）
- Element Plus 风格对话框（修改账单、添加预算、异常预警等）

## 技术栈

| 层级 | 技术 |
|------|------|
| UI | View + ViewModel（MVVM）、ViewBinding、Material |
| 本地 | Room、SQLite |
| 云端 | Supabase（REST、Storage、Edge Functions） |
| 后台能力 | Foreground Service、NotificationListenerService、`AlarmManager`、`BroadcastReceiver` |
| 其他 | ML Kit OCR、Apache POI（Excel） |

## 项目结构

```
app/src/main/java/com/example/tallybook/
├── data/                    # Model：Room、Repository、Supabase 客户端
│   ├── local/
│   ├── remote/
│   └── repository/
├── presentation/
│   ├── auth/                # 登录、注册
│   ├── main/                # 主界面 Tab（home / bill / add / mine）
│   └── feature/             # 独立功能页
│       ├── autobook/        # 智能记账（定时 + 通知监听）
│       ├── billmanage/      # 账单导入导出
│       ├── budget/          # 预算管理
│       ├── category/        # 分类管理
│       ├── feedback/        # 问题反馈
│       ├── legal/           # 用户协议、隐私政策
│       ├── profile/         # 个人信息
│       └── settings/        # 更多设置
├── service/                 # 前台 Service（通知栏今日收支看板）
├── utils/                   # 偏好、ElementPlusDialog、调度工具等
└── MyApplication.kt
```

详细分层与模块说明见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 克隆后需要自行补充的内容

> 仓库中**不包含**你的个人密钥、签名证书和本机 SDK 路径。  
> 下列项请按自己的 Supabase 项目与环境配置；未配置时，部分功能不可用（见文末对照表）。

### 1. 必改：Supabase 客户端配置

**文件：** `app/src/main/java/com/example/tallybook/data/remote/SupabaseConfig.kt`

```kotlin
const val BASE_URL = "https://YOUR_PROJECT.supabase.co"
const val ANON_KEY = "YOUR_SUPABASE_ANON_KEY"
```

在 [Supabase Dashboard](https://supabase.com/dashboard) → **Project Settings → API** 中获取：

- **Project URL** → `BASE_URL`
- **anon public** key → `ANON_KEY`

> 若仓库里仍是作者示例值，请务必换成**你自己的项目**，并确认生产环境已配置 **RLS（行级安全）**。  
> `isConfigured()` 会在 URL 含 `YOUR_PROJECT` 或 Key 含占位符时视为未配置。

---

### 2. 必做：Supabase 数据库与 RPC

在 Supabase **SQL Editor** 中按依赖顺序执行 `docs/` 下脚本（至少包括）：

| 脚本 | 用途 |
|------|------|
| [docs/supabase_app_users.sql](docs/supabase_app_users.sql) | 应用用户表 `app_users` |
| [docs/supabase_user_auth_rpc.sql](docs/supabase_user_auth_rpc.sql) | 登录/注册 RPC：`app_login`、`app_register` |
| [docs/supabase_cloud_records.sql](docs/supabase_cloud_records.sql) | 云端账单 `cloud_records` |
| [docs/supabase_cloud_tables.sql](docs/supabase_cloud_tables.sql) | 分类、预算、自动记账规则、预警设置等 |
| [docs/supabase_profiles.sql](docs/supabase_profiles.sql) | 用户公开资料 `cloud_user_public_info` |
| [docs/supabase_user_feedback.sql](docs/supabase_user_feedback.sql) | 问题反馈表 |

完整合并版可参考 [docs/thesis_appendix_supabase_schema.sql](docs/thesis_appendix_supabase_schema.sql)。

**说明：** 部分 SQL 注释中写的是开发阶段关闭 RLS；**公开仓库 / 正式上线前请自行收紧 RLS 与 Storage 策略**，不要长期对 anon key 完全开放。

---

### 3. 必做：Supabase Storage 存储桶

代码中写死了以下 **Bucket 名称**，需在 Supabase Storage 中创建（或改 Kotlin 代码与之一致）：

| Bucket | 代码位置 | 用途 |
|--------|----------|------|
| `avatars` | `SupabaseUserPublicInfoService.kt` | 用户头像 |
| `receipt-images` | `SupabaseReceiptImageService.kt` | 小票图片 |
| `feedback-images` | `SupabaseFeedbackService.kt` | 反馈截图 |

并为 anon / authenticated 角色配置上传、读取策略（见 Supabase Storage Policies）。

---

### 4. 可选但影响 AI 功能：Edge Functions

拍照 AI 解析依赖 Supabase Edge Function，默认配置为：

| 项 | 值 |
|----|-----|
| 文件 | `SupabaseReceiptAiService.kt` |
| 函数 slug | `smooth-service` |
| 路径示例 | `/functions/v1/smooth-service/app/receipt/parse` |

你需要：

1. 在 Supabase 部署兼容的 Edge Function（或自建 HTTP 服务并改 URL）；  
2. 若 slug 不同，修改 `functionSlug` 与请求路径。

**未部署时：** 本地 OCR 仍可用，但 AI 解析入账、部分云端小票流程会失败。

---

### 5. 本地环境（Android Studio 自动生成，勿提交 Git）

| 文件 | 说明 |
|------|------|
| `local.properties` | SDK 路径，打开项目后由 IDE 生成 |
| `.idea/workspace.xml` 等 | 个人 IDE 状态，已在 `.gitignore` 忽略 |

---

### 6. 可选：Release 签名与包名

| 项 | 说明 |
|----|------|
| **Release 签名** | 当前 `app/build.gradle.kts` 未内置 `signingConfigs`。打 Release APK 需自行添加签名配置；`*.jks` / `*.keystore` 勿提交（已在 `.gitignore`）。 |
| **applicationId** | 默认为 `com.example.tallybook`，上架或开源可改为自己的包名，并同步改 `namespace`、Manifest 等。 |

---

### 7. 可选：文案与协议

| 文件 | 说明 |
|------|------|
| `app/src/main/res/values/strings.xml` | 应用名、`user_agreement_content_html` 等协议正文可按需修改 |
| `presentation/feature/legal/` | 用户协议、隐私政策页面展示上述 HTML |

---

### 8. 设备权限（非改代码，使用时需用户授权）

| 能力 | 权限 / 设置 |
|------|-------------|
| 语音记账 | `RECORD_AUDIO` |
| 拍照记账 | `CAMERA`、相册读取 |
| 通知监听自动记账 | 系统「通知使用权」+ 应用内开关（智能记账 → 自动记账） |
| 定时记账 | `SCHEDULE_EXACT_ALARM`（Android 12+ 需在系统设置中允许精确闹钟）、`RECEIVE_BOOT_COMPLETED` |
| 通知栏今日收支看板 | `POST_NOTIFICATIONS`、`FOREGROUND_SERVICE` |
| 云端功能 | 网络 `INTERNET` |

---

## 后台能力说明

| 能力 | 实现 | 入口 |
|------|------|------|
| 定时记账 | `AlarmManager` → `TimingBookAlarmReceiver` → 写入 Room | 我的 → 智能记账 → 定时记账 |
| 开机恢复闹钟 | `TimingBookBootReceiver`（`BOOT_COMPLETED`） | 自动 |
| 通知自动记账 | `AutoBookNotificationListenerService` | 智能记账 → 自动记账 |
| 通知栏看板 | `TodayDashboardForegroundService` | 我的 → 更多设置 → 通知栏看板 |

---

## 功能与配置依赖对照

| 功能 | 仅本地 Room | 需 SupabaseConfig | 需 SQL 表 | 需 Storage | 需 Edge Function |
|------|:-----------:|:-----------------:|:---------:|:----------:|:----------------:|
| 登录 / 注册 | — | ✅ | ✅ RPC | — | — |
| 手动记账、首页、预算（本地） | ✅ | — | — | — | — |
| 定时记账、通知栏看板 | ✅ | — | — | — | — |
| 通知监听自动记账 | ✅ | — | — | — | — |
| 云端同步账单 / 元数据 | — | ✅ | ✅ | — | — |
| 头像 / 资料同步 | — | ✅ | ✅ | ✅ `avatars` | — |
| 问题反馈（含图） | — | ✅ | ✅ | ✅ `feedback-images` | — |
| 小票图上传 | — | ✅ | — | ✅ `receipt-images` | — |
| 拍照 AI 入账 | — | ✅ | ✅ | 可选 | ✅ |
| Excel 导入导出 | ✅ | — | — | — | — |
| 异常消费预警 | ✅ | — | — | — | — |

---

## 环境要求

- Android Studio Ladybug 或更高
- JDK 11（项目 `compileOptions` / `jvmTarget` 为 11）
- minSdk 29 / targetSdk 36

## 快速开始

1. 克隆仓库，用 Android Studio 打开 `TallyBook`。
2. 等待 Gradle Sync（会自动生成 `local.properties`）。
3. 按上文 **§1–§3** 配置 Supabase，并执行 SQL。
4. （可选）部署 Edge Function，见 **§4**。
5. 连接设备或模拟器，运行 **app**。

## 构建 Release

1. 生成 keystore（仅本地保存）。
2. 在 `app/build.gradle.kts` 增加 `signingConfigs` 与 `release` 签名引用。
3. **Build → Generate Signed Bundle / APK**。

## 推送到 GitHub

```bash
git add .
git commit -m "Initial commit: TallyBook"
git branch -M main
git remote add origin https://github.com/<your-username>/TallyBook.git
git push -u origin main
```

提交前请确认未包含 `local.properties`、`*.jks`、`SupabaseConfig.kt` 中的真实密钥、`app/release/*.apk`（见 `.gitignore`）。

## 开源说明

毕业设计项目，持续维护中。欢迎 Issue 与 PR。
