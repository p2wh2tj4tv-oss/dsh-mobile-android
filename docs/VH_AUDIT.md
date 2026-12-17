# 100dvh / 100vh 修复后的全量排查（v1.11）

日期：2026-12-17 · 状态：高优先级 UI 逐项实测通过 · 无需再改代码

## 背景

v1.11 修复了 WebView 无 layoutParams 导致 `100vh = 100dvh = 0` 的问题。
修后：键盘收起 `100vh/dvh = 782`；键盘打开 `445`。以下所有用过 `vh/dvh` 的 DSH 弹层／页面都应恢复。

## 源码扫描

`@deepseek-ai` 客户端源码里 `vh/dvh/vmin/vmax` 共 **38 个文件 / 51 处**：

- 菜单类：`Menu.module.css` 6 处 — 所有 Menu 的 max-height
- 问题选择卡：`QuestionComposer.module.css`（`min(60vh,520px)`）
- 权限审批：`ApprovalPanel.module.css`（`100dvh - ...`）
- 其他大容器：DirectoryBrowser、SettingsRoot、ModelsSection、ContextMeter、stat-dialog、
  SessionPanel、dockkit、subagent、schedule/picker、plugin-manager、shortcuts、timeline、
  documentpreview、agent-preset 等
- 登录/onboarding 等静态页：`login-page.ts`、`DesktopOnboarding.module.css`

## 逐项实测（v1.11，模拟器 Android 16）

| 项目 | 结果 |
|---|---|
| Access mode 菜单（欢迎页 + 旧会话） | ✅ 110px，max-height 758 |
| Select model 菜单（欢迎页 + 旧对话） | ✅ 正常，含 Model/Effort/Agent teamwork |
| `ask_user_question` 选项卡 | ✅ 选项显示，点「能看到」→ Submit 成功 |
| Choose workspace | ✅ 216×157 |
| Standard mode | ✅ 324×434 |
| More（侧栏） | ✅ 288×76（Browse other plugins / Create your plugin） |
| Account menu | ✅ 144×110（Settings/Feedback/Sign out） |
| 会话操作菜单（Session actions） | ✅ 144×259 |
| Workspace actions for 工作区 | ✅ 158×151 |
| ContextMeter 39% | ✅ 264×142（~406K/1M 明细） |
| This session's usage details | ✅ 388×415（Token usage） |
| More actions | ✅ 203×191 |
| More conversation views | ✅ 288×76 |
| Session panel | ✅ 右侧面板正常（Environment / Background jobs / Computer use） |
| Expand bottom panel | ✅ Files/Side Chat/Git/Clues/Tasks/Terminal |
| Add workspace… → DirectoryBrowser | ✅ 364×500，目录列表完整 |
| Settings 弹窗 | ✅ 412×782（Account/General/Models/…） |
| Automation tasks 页 | ✅ 加载推荐任务列表 |
| Plugins / Plugin Market / Bots / Balance & usage 页 | ✅ 都正常加载 |
| ApprovalPanel 权限审批 | ✅ 显示 Waiting for approval + 说明 + `pwd` + Reject/Allow once |
| 手机端点 Allow once | ✅ 审批消失，`pwd` 执行成功并返回工作区路径 |
| 键盘闪框回归（v1.10 修复） | ✅ innerHeight 782→445，模拟 445→480 时 root 锁 445 |

## 未逐一点开的低频面

`Tooltip`、`DetailDocument`、`subagent catalog`、`schedule ClockPicker/PickerPopover`、
`shortcuts Reference`、`Sidebar document preview FontNotice`、`timeline`、`forge`、`inspector`、
`mcp oauth` 页面等：它们用的是同一个已修的 `vh/dvh` 单位，没有单独触发入口；源码扫描
确认无其他依赖。后续用到这些界面再发现异常另记。
