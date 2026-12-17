# v1.12 首页设计整改

范围：`ui/ConnectScreen.kt`（DSHM 自己的连接首页）+ `DshWebScreen` 顶部栏。
DSH 内部的欢迎页/插件 UI 不改，保持响应式与动态插件。

## 改动

- 品牌区：封面头像 + 「DSHM / DeepSeek Harness 手机版」
- 封面 Hero 卡（172dp 圆角 + 深蓝渐变）：文案「把 DeepSeek Harness 放进口袋 / 连上电脑 · 同一个会话 · 同一批插件」
- 「连接电脑」引导：原大段文字 → 3 步编号卡（圆点蓝底 + 序号）
- 登录链接框：18dp 圆角、独立 label、等宽文字、显示/隐藏、剪贴板粘贴/清空
- 错误：从裸红字 → `errorContainer` 卡片（标题「连接失败」+ 原因）
- 连接按钮：54dp 高圆角按钮；`busy` 时显示 18dp `CircularProgressIndicator` +「正在连接…」
- 新增「连不上？」提示卡：DSH 在运行 / 手机 Tailscale / 安卓只能一个 VPN（Clash 会顶掉）
- 页脚凭据提醒；内容限制 max 480dp 居中（平板也不拉扯）
- WebView 顶栏：32dp 封面头像 + DSHM（titleMedium Bold）+ 副标题；刷新保留

## 验证

- 模拟器 412×782：ConnectScreen 截图 `screenshots/dshm-v1.12-connect.png`；顶栏截图 `screenshots/dshm-v1.12-web-topbar.png`
- 清数据 → 首页；恢复 prefs → 自动连接成功，`innerWidth=412 innerHeight=782 root=782`
