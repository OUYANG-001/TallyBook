# TallyBook 架构说明

## 分层（MVVM）

```
┌─────────────────────────────────────────┐
│  View (Activity / Fragment)             │
│  - ViewBinding / 权限 / Intent / Dialog │
└─────────────────┬───────────────────────┘
                  │ observe StateFlow / collect Effects
┌─────────────────▼───────────────────────┐
│  ViewModel                              │
│  - UiState、业务逻辑、协程               │
└─────────────────┬───────────────────────┘
                  │
┌─────────────────▼───────────────────────┐
│  Model (data/)                          │
│  - Repository → Room DAO / Supabase     │
└─────────────────────────────────────────┘
```

## 包命名约定

| 包路径 | 职责 |
|--------|------|
| `presentation.auth.*` | 登录、注册 |
| `presentation.main.*` | 底部 Tab 主流程 |
| `presentation.feature.<name>.*` | 从「我的」等功能入口进入的独立页面 |
| `data.local` | Room 实体、DAO、Database |
| `data.remote` | Supabase 与 AI 相关 HTTP 服务 |
| `data.repository` | 对 UI/ViewModel 暴露的数据访问 |
| `utils` | 偏好设置、工具类、日志 |

## 功能模块与入口

| 模块 | 主要类 | 入口 |
|------|--------|------|
| 主界面 | `MainActivity`, `MainViewModel` | 登录成功后 |
| 首页 | `HomeFragment`, `HomeViewModel` | Tab 0 |
| 账单统计 | `BillFragment`, `BillViewModel` | Tab 1 |
| 记账 | `AddFragment`, `AddViewModel` | Tab 2 |
| 我的 | `MineFragment`, `MineViewModel` | Tab 3 |
| 分类 | `CategoryManageActivity` | 我的 → 分类管理 |
| 预算 | `BudgetManageActivity` | 我的 → 预算管理 |
| 账单管理 | `BillManageActivity` | 我的 → 账单管理 |
| 智能记账 | `SmartBookActivity` | 我的 → 智能记账 |
| 个人信息 | `ProfileActivity` | 我的 → 个人信息 |
| 更多设置 | `SettingsActivity` | 我的 → 更多设置 |

## 云端同步

`MainViewModel` 负责：

1. 冷启动 / 回前台防抖同步
2. 账单 down-then-up + 元数据（分类、预算、规则、预警设置）
3. 异常消费检测与 UI 效果下发

子页面通过 `MainActivity.requestCloudSync()` 触发增量同步。

## 自动记账

- 开关与偏好：`AutoBookViewModel` / `SharedPreferences("auto_book")`
- 通知监听：`AutoBookNotificationListenerService`
- 解析通知文本并入账（测试入口在 `SmartBookActivity`）

## 后续可演进方向

- **Hilt**：替代各 Activity 内手写 `ViewModelFactory`
- **模块化**：`:core:data`、`:feature:budget` 等多 module
- **应用 ID**：由 `com.example.tallybook` 改为个人域名反写（需改 `applicationId` 与 Manifest）
