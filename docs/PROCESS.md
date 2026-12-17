# 过程记录：把 DSH 装进口袋

> 时间：2026-12-17。这是脱敏后的开发记录：所有真实账号、Tailnet 名称、IP、设备名、本机目录、
> 会话 ID、登录 token、截图和聊天内容都没有收进来。文中尖括号里的值都是占位符。

## 目标

用一个 Android 手机客户端连接**自己电脑上的 DeepSeek Harness Desktop Host**，看到和电脑
相同的会话列表，并能直接接着同一个会话聊——不是再起一个独立的聊天应用，也不是第二个写
同一个 home 的 DSH Host。

另外希望出门也能用（所以需要一条私有远程通道），并在 Android 模拟器里完成安装和验证。

## 0. 先摸清 DSH Host 的几个事实

- DSH 的会话是**单写者模型**：同一个 DSH home 同时只允许一个会写会话的 Host。曾经起过第二个
  本地 Host 想看会话，结果能读不能写，prompt 被 `session/writer-held` 挡住。于是放弃第二 Host，
  必须连 Desktop 自己正在用的那个 Web Host。
- Desktop Host 只监听 `127.0.0.1` 的一个高位端口，重启后端口会变，以当前界面/环境给出的
  Web URL 为准。
- 默认登录使用的是内存中的桌面 session cookie，浏览器 profile 的 cookie 数据库里没有。
  DSH 又挂了启动 token 认证：打开一次 `http://127.0.0.1:<port>/?token=<token>` 就会换到
  一个可用的浏览器 cookie。我们由此确定了登录链接的形式。
- Host 还做什么来源信任检查：非 loopback Host 必须先加入 `connection.config.trustedHosts`，
  否则会返回 403；不填地址也会返回 401（认证缺失）。

### 拿登录链接

登录链接里的 token 由 Host 启动时生成。我们写了一个很小的 DSH Cordis 插件放在
`tools/host-login-plugin/`：

- inject `webApp`、`webServer`
- `ctx.webApp.getAdvertisedUrl()` 取当前主机地址
- emit `webserver/entry-url` 事件拿带 token 的 entry
- 写到本机 `/tmp/dsh-mobile-host-login.json`（`0600`）

**踩坑：热重载死锁** —— 第一版在 `apply` 里等待 `loader.await()`，而热重载时 loader 又在等
插件，两边互相等，Host 卡住。改成在 `apply` 里用 `setTimeout` 稍微延迟取链接（不 await
loader）之后，修改配置触发的热重载就不再卡住了。

顺便记录一个 DSH 通道清单的细节：`webserver/entry-url` 需要先注册监听，再调用
`ctx.emit(ctx.webServer, ...)`；先调用时返回空，所以用短定时器重试 30 次（500ms 间隔）。

## 1. 第一版：WebView 外壳（验证了通路，但最终淘汰）

最初的 Android 客户端是一个 WebView 外壳：

- 用户粘贴登录链接，App 拆出 base 与 token；WebView 先打开 Pinggy 的提示页，调页面上的
  `access()`，再自动提交 DSH 登录页的 token 表单，然后进入 DSH Web UI。
- 当时临时外网入口用的是免费 Pinggy 隧道：60 分钟会过期，而且大包（两个约 7MB 的插件 bundle）
  很慢，10 秒主 JS 超时导致过白屏；刷新一次靠缓存加载成功。**证明同一个 Desktop Host 的同一个
  会话确实能在手机上载入**，也成功从手机端发过测试消息。
- 遇到 `html/body/#root` 高度为 0 的 WebView 问题（DSH 页面白屏），用 JS 把高度设成视口高度
  的硬补丁解决；但它带来了新的排版问题。

最终它被淘汰的原因不是“连不上”，而是“不好用”：

1. DSH Web UI 是桌面端优先的界面，手机小屏会出现文字/栏位叠在一起。
2. 免费隧道 60 分钟过期、会被限流、会 `ERR_EMPTY_RESPONSE`，这条路反复失败。
3. WebView 的整页高度补丁还导致新的布局异常。

结论：连接通道已经打通，但**塞一个电脑网页并不是真正的手机版本**。于是重做 Android 原生
界面。

## 2. 换成 Tailscale 的私有 HTTPS 通道

免费隧道的替代方案是 Tailscale：

1. 电脑和 Android 手机各安装 Tailscale 并登录同一账号；手机端开 VPN 开关。
   如果所在网络打不开登录页，要在登录时临时使用能访问外网的网络，登录成功后按需关闭。
2. 在 Tailscale 管理页启用 MagicDNS 与 HTTPS certificates。第一次执行
   `tailscale serve --bg http://127.0.0.1:<port>` 时，它会在 tailnet 没启用 HTTPS 时停在
   确认链接上；在管理页点 Enable HTTPS 之后再执行（命令可带 `--yes` 自动确认）就会成功。
3. 成功后的形态是：`https://<tailnet-host>/` → Tailscale Serve → `127.0.0.1:<port>`。
4. 把 `<tailnet-host>` 和它的 Tailscale IP 加入 DSH 的 `trustedHosts`，通过改 Cordis patch
   触发 DSH 热重载（现在插件死锁已修好，改动自动生效）。
5. 验证：未登录访问返回 401（说明 Host 信任了该域名），带 token 的链接返回 303（登录成功），
   接着用获得 cookie 调 `session/list` API 返回 200。

之后检查 Tailscale 的 peer 列表：手机上线，`tailscale ping` 通过 DERP 或直连会回 pong。

> 这一段经验：**临时公网隧道不适合作为长期入口**；Tailscale Serve 的地址固定，只在自己的
> tailnet 内可见，也不需要把端口暴露到公网。

## 3. 原生界面的 RPC 从哪里来

决定做原生以后，桌面 Web UI 就不能用了——只能直接调 DSH 的接口。从安装包里的
`@deepseek-ai/dsh-api-session-controller` 源码/类型定义和 `typert.remote-client.js` 找端点：

- DSH 网关的 RPC 是一个 JSON 信封：
  `{"type":"client-request","rpcId":"<uuid>","method":"<endpoint>","payload":{"args":{...}}}`
- `session/list` 的 args 是 `{"_request":{}}`（参数名是自动生成的 `_request`）
- `session/page` 的 args 是 `{"request":{"address":{"kind":"session","sessionId":"..."},"maxMessages":60}}`
- `session/prompt` 的 args 是
  `{"request":{"requestId":"<uuid>","sessionId":"...","mode":"queue","content":[{"type":"text","text":"..."}],"clientTimeZone":"..."}}`
- 从 `dsh-client-ui-conversation/src/client/service.ts` 看到 Web 编辑器发送普通消息也是
  `mode: 'queue'`，于是原生端也照这个语义发。

调用时最初遇到三层校验错误，正好帮我们确认了信封结构：

1. `invalid client-request message` → 缺 `type`、`rpcId`、`method`、`payload`；
2. `Remote payload must contain exactly one plain-object args field` → payload 必须是
   `{"args":{...}}`；
3. `missing "_request"` → 参数名要和 descriptor 里的形参名一致。

`session/list` 返回 `value.items[]`，其中 `projections.values.title` 是标题，另有
`sessionId`、`updatedAt`、`running`、`cwd`。有些会话没有 title，要显示「未命名会话」，不能
直接 `optString` 得到字符串 `"null"`。

`session/page` 的 `value.records[]` 里每条是 `{"type":"event","event":{...}}`。我们只取两种：

- `user/message`：`data.content[]` 里 `type=="text"` 的 text 拼起来；带
  `<system-reminder>` 的内部提醒跳过
- `assistant/message`：`data.message.content[]` 里的文本块（reasoning 块不显示）

一条 assistant 消息通常由多个事件叠起来，所以 `maxMessages: 60` 的结果可能包含几百条记录。
页面只显示最近一次 `session/page` 的 60 条消息。更详细的样例见 `docs/API-NOTES.md`。

## 4. 原生 Android 实现

- `DshApi.kt`：OkHttp + 内存 CookieJar + 上面的 client-request；登录就是普通 GET 带 token 的
  链接，响应的 Set-Cookie 自动存到 CookieJar。
- `DshViewModel.kt`：`DshScreen.CONNECT / SESSIONS / CHAT` 状态；连接、会话列表、消息、发送；
  进入聊天后每 2.5 秒拉一次 `session/list`（running）和 `session/page`（消息）。
- `SessionScreens.kt`：会话列表卡片、聊天消息气泡、输入框和发送按钮；`BackHandler` 返回。
- `ConnectScreen.kt`：粘贴登录链接、显示错误、加载态。
- 只支持文字消息；不支持附件、新建会话、取消回复，不渲染 Markdown 和 tool call。
- 包名用中性 `com.dshmobile.app`，和之前私有版不同，所以不能直接覆盖升级。

Web 编辑器在发送后会立刻显示本地的乐观消息；原生版选择更简单的方案：发送成功后用
`session/prompt` 的 `accepted` 确认收下，等下一次轮询把消息/回复呈现出来。轮询期间也
保持「正在回复…」的提示。

## 5. 模拟器验证

- 模拟器 AVD：Android 16（API 36）+ Pixel 10 配置
- 装 APK 后，由于模拟器不在 tailnet 里，用 `adb reverse tcp:<port> tcp:<port>` 把电脑
  的 DSH 端口映射到模拟器，再输出一个 `http://127.0.0.1:<port>/?token=...` 的本地登录链接。
- 结果：会话列表 5 条（包括一个「正在运行」的会话）；点进去能看到历史消息；在输入框里
  输入 `Native UI test from Compose` 并发送。
- 验证不是只看 UI：会话日志里出现 `agent/inbox/spliced` 事件，目标为 next-turn，内容正是
  这条测试消息 → 说明**同一个 session** 的收件箱收到了。
- 真机阶段：手机 Tailscale 连接到电脑，已确认 peer 在线并能互相 ping；原生 UI 在真机上的
  完整回归还没有做。

## 6. 回看：哪些决定起到了作用

- 坚持用 Desktop 的**同一个 Host**而不是复制会话：保证手机看到的对话和电脑上的完全一致。
- 承认 WebView 路线失败，不再花时间调“桌面网页手机排版”，改原生界面。
- 读 DSH 的源码和类型定义来确认 RPC，不猜接口。
- 用临时隧道试通后就换掉：它证明链条可行，但不能交付。
- 把凭证与公开仓库彻底分开；本文只写过程。
