# DSHM — DeepSeek Harness 的 Android 手机版

用 Android 手机连接自己电脑上的 **DeepSeek Harness Desktop Host**，在手机上看到完整 DSH
界面、同一批会话和同一个会话，以及 DSH 自己的全部插件 UI。

> 当前版本：**1.12**（脱敏公开源码）。公开源码使用中性包名 `com.dshmobile.app`，与作者私有
> 构建的包名不同。DSH 仍是预览版，内部接口可能变化。非官方项目。

## 现在的形态

- 登录后直接进入 **DSH 自己的完整手机 Web 界面**（没有单独的「简化模式」）
- 侧栏、插件、插件市场、自动化任务、机器人、余额与用量等全部来自 DSH 的插件插槽，
  新装插件加的侧栏项会自动出现
- 手机 viewport + DSH 的 480/600/760px 媒体查询；`window.innerHeight` 动态设高并听 `resize`
- 手机上传文件：`＋ → File → 添加照片或文件`
  - 从相册选择照片 → Android Photo Picker（多选、只授权所选照片）
  - 选择文件 → Android SAF 文档选择器（多选）
- DSH 只接受 PNG / JPEG / WebP / GIF 的图片；手机端的 HEIC/HEIF 等会在**导入阶段**转成
  JPEG（透明图转 PNG），最长边 4096
- 普通文件（txt、pdf、docx、xlsx、pptx…）**原样上传，不转格式**
- 已实测手机上传 `.txt`、`.docx`、`.xlsx`、`.pptx`，DSH 能读出内容
- 回车发送后自动重新聚焦输入框，软键盘不收起（不会「向上闪框」）
- 目录名显示兼容 macOS/Linux `/` 和 Windows `\`，提示文案不假设 Mac

详细的踩坑记录见 [docs/PROCESS.md](docs/PROCESS.md)、[docs/API-NOTES.md](docs/API-NOTES.md)
和 [CHANGELOG.md](CHANGELOG.md)。

## 工作方式

```mermaid
flowchart LR
  P["Android phone<br/>DSHM"] -->|Tailscale HTTPS| S["Tailscale Serve"]
  S -->|127.0.0.1:port| H["DSH Desktop Host"]
  H --> D[("同一份 DSH 会话")]
```

1. 电脑上的 DSH Host 只监听 `127.0.0.1` 的一个端口
2. 用 Tailscale Serve 把它以私有 HTTPS 暴露在 tailnet 里：`https://<tailnet-host>/`
3. 手机 App 用 DSH 的登录链接换 cookie，然后 WebView 打开这个地址
4. `trustedHosts` 里要加入该 tailnet host，否则 DSH 会返回 403

## 使用

1. 电脑和 Android 手机装并登录同一个 Tailscale 账号；电脑运行 DSH
2. 在 Tailscale 管理页启用 MagicDNS 和 HTTPS Certificates
3. 电脑执行 `tailscale serve --bg http://127.0.0.1:<port>`
4. 把 tailnet host 加进 DSH 的 `connection.config.trustedHosts`
5. 在电脑的 DSH 取一个带启动 token 的登录链接：`https://<tailnet-host>/?token=<token>`
6. 手机 App 粘贴登录链接 → 进入完整 DSH 界面

## 源码结构

```
app/src/main/kotlin/com/dshmobile/app/
  DshApi.kt                 DSH RPC（session/list、session/page、session/prompt）与登录
  DshViewModel.kt           连接、会话状态、登录 URL 持久化
  ImageImportNormalizer.kt  导入时把 HEIC 等转成 DSH 支持的图片格式
  ui/DshWebScreen.kt        DSH 完整界面（WebView）、viewport/高度修复、附件选择面板
  ui/ConnectScreen.kt       登录链接输入
tools/host-login-plugin/    可选的本机登录链接导出插件（内含 token 输出，勿提交输出）
docs/                       过程与接口笔记
```

## 构建

```bash
export JAVA_HOME=/path/to/jdk
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

Kotlin 2.3.20 · AGP 9.5.3 · Gradle 9.6.0 · compileSdk/targetSdk 37 · minSdk 26 ·
OkHttp 4.12.0

## 相关软件链接

- DeepSeek Harness：https://github.com/deepseek-ai/deepseek-harness
- 官网：https://deepseek.com/harness
- Tailscale：https://tailscale.com/download
- Tailscale Serve：https://tailscale.com/kb/1242/tailscale-serve
- 开启 HTTPS：https://tailscale.com/kb/1153/enabling-https
- Android Studio：https://developer.android.com/studio
- Android 命令行工具：https://developer.android.com/studio#command-line-tools-only
- Platform tools：https://developer.android.com/tools/releases/platform-tools
- Jetpack Compose：https://developer.android.com/compose
- OkHttp：https://square.github.io/okhttp/

## 隐私

- 登录链接/token 等于 DSH 控制权，别公开分享；本仓库不含任何真实 token、cookie、
  tailnet 域名/IP、设备名、会话 ID、聊天内容或截图
- `.gitignore` 排除了 APK、local.properties、current-login-link 等本机文件
