# 版本记录

- **1.0**：WebView 原型。能通过登录链接连接同一个 DSH Host 和会话，但 DSH 的电脑版页面在手机小屏上会挤压重叠，最终放弃。
- **1.1**：改原生 Compose：会话列表 + 聊天 + 轮询。
- **1.2**：加搜索、工作区筛选、新会话；过滤 IM 的 `<im-message>` / `<im-chat>` 包装；修复切会话旧请求覆盖新会话的竞态。
- **1.3**：回到 **DSH 自己的完整 Web UI**（保证插件侧栏、插件市场、自动化、机器人、余额等动态功能自动出现）。关键修复：`useWideViewPort` 让 innerWidth=412 而不是 980；等 DOM 挂载后再把 html/body/#root 高度设为 `window.innerHeight`（并在 resize 时重算）。
- **1.4**：DSH 的 File 菜单触发自定义附件面板（照片/文件）；回车发送后自动重新聚焦输入框，键盘不收起（不再「向上闪框」）。
- **1.5**：移除原生「简洁模式」和返回箭头；登录后只有一个完整 DSH 界面。
- **1.6**：导入时把 DSH 不支持的图片（HEIC/HEIF 等）在 Android 端转成 JPEG/PNG；跨平台目录名处理（macOS/Linux `/`、Windows `\`）；“Mac”文案改成“电脑”。

已实测（Android 16 模拟器）：

- 手机 Photo Picker / SAF 文件选择器选图、选文件
- `.txt` 上传后被 DSH 读出正文
- HEIC → JPEG 在导入阶段完成，DSH 接收成功
- `.docx` / `.xlsx` / `.pptx` 原样上传后 DSH 用 Office 技能读出内容
- **1.7**：回车后立即并以 25ms 间隔保持输入框焦点 800ms，避免软键盘短暂收起再弹出的「闪框」；公开仓库与 v1.7 同步。
- **1.8**：根据手机录屏定位“闪框”其实是中文输入法候选栏收起导致 `window.innerHeight` 变、页面重排；改为键盘打开时只随键盘变高缩小、不随候选栏收起立刻恢复，等键盘完全关闭才恢复全高。
- **1.9**：回退到此前确认有效的 v1.4 焦点逻辑（回车后 250ms 再 focus contenteditable，单次）。
- **1.10**：实测发现 Android 16 edge-to-edge 下 `adjustResize` 没让 WebView 随键盘缩小（键盘弹出 innerHeight 仍 782，只靠页面滚动露输入框），这才是候选栏收起时闪框的根因。给 WebView 容器加 `imePadding()`（键盘弹出 innerHeight 782→445），并恢复高度锁：键盘打开时只随变高缩小、不随候选栏收起（445→480）立刻恢复，等键盘关闭回到 782。
- **1.11**：修复 Access mode / Select model 菜单打开后被压成一条线（100dvh=0）。根因是 AndroidView 里 WebView 创建时没有 layoutParams，Chromium 把初始 viewport 高度算成 0；显式设 MATCH_PARENT 后 100dvh 从 0→782，菜单 max-height 0→758px、高度 8→110px。
- **1.12**：首页设计整改（封面 Hero、3 步引导、错误卡、连接 loading、连不上提示、480dp 限宽）+ WebView 顶栏封面头像。
