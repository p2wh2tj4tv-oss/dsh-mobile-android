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
