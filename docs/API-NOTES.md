# DSH RPC 笔记（基于 0.3.0-rc.3 的源码阅读）

本文只记录写原生客户端时用到的内部 RPC。它来自 DSH 安装包里的
`@deepseek-ai/dsh-api-session-controller` 类型/源码和 `dsh-client-connection`，不是官方公开
API 文档。DSH 版本变化后接口可能失效。

## 请求信封

所有端点的 HTTP 形式一样：`POST https://<host>/api/<endpoint>`，JSON body：

```json
{
  "type": "client-request",
  "rpcId": "<uuid>",
  "method": "session/list",
  "payload": { "args": { "_request": {} } }
}
```

响应：

```json
{
  "type": "server-response",
  "rpcId": "<same uuid>",
  "result": { "ok": true, "value": { } }
}
```

失败时 `result` 为：

```json
{
  "ok": false,
  "error": { "code": "gateway/...", "message": "...", "details": {} }
}
```

常见校验错误（正好可以用来确认信封形状）：

- `invalid client-request message` → 少了 `type` / `rpcId` / `method` / `payload`
- `Remote payload must contain exactly one plain-object args field` → `payload` 必须是 `{"args":{...}}`
- `missing "_request"` → `args` 里的字段名要看该 Remote 方法的形参名

认证：先带着启动 token GET 登录链接（`GET /?token=<token>`），服务器会 Set-Cookie；
之后对 `/api/...` 的请求带 cookie 即可。`trustedHosts` 里必须包含请求的 Host。

## session/list

请求：

```json
{"type":"client-request","rpcId":"<uuid>","method":"session/list","payload":{"args":{"_request":{}}}}
```

重要的返回字段（路径是相对于 `result.value`）：

- `items[]`
  - `sessionId`：会话 id
  - `updatedAt`：毫秒时间戳
  - `running`：当前是否有活着的 turn
  - `cwd`：工作区路径（本仓库源码不使用它的完整路径）
  - `projections.values.title`：标题（可能没有）
  - `projections.values.goal`：如果该会话有 goal
  - `projections.values.modelSelection` 等

注意：`projections.values` 里没有标题时不能用 `optString("title")` 得到 `"null"` 作为标题；
原生客户端用 `(values.opt("title") as? String)?.takeIf { it.isNotBlank() } ?: "未命名会话"`。

## session/page

取某会话的一页历史（冷安全、按消息对齐）：

```json
{
  "type": "client-request",
  "rpcId": "<uuid>",
  "method": "session/page",
  "payload": {
    "args": {
      "request": {
        "address": {"kind": "session", "sessionId": "<session-id>"},
        "maxMessages": 60
      }
    }
  }
}
```

`result.value`：

- `cursor`：数字，当前页游标
- `hasMore`：是否还有更早历史
- `records[]`：一条历史记录，核心是 `record.event`
  - `type`、`seq`、`time`、`data`
  - 会有很多内部事件：`step/start`、`step/end`、`tool/call`、`tool/result`、`job/registered`、
    `job/settled`、`assistant/attempt`、`user/message`、`assistant/message`、
    `agent/inbox/spliced`、`session-log-deepseek/delivery-accepted` 等
  - `maxMessages: 60` 的页可能有 300-400 条 record，因为一次 assistant 消息跨多个 step。

只显示文本消息时用：

- `user/message` → `data.content[]` 中 `type=="text"` 的 `text` 块。`data.source.kind` 是
  `"user"`；有些 user message 只是 `<system-reminder>` 内部提醒，UI 要跳过。
- `assistant/message` → `data.message.content[]` 中 `type=="text"` 的文本块；
  `type=="reasoning"` 是思考，不是最终回答；`type=="tool-call"` 可忽略。

## session/prompt

```json
{
  "type": "client-request",
  "rpcId": "<uuid>",
  "method": "session/prompt",
  "payload": {
    "args": {
      "request": {
        "requestId": "<uuid>",
        "sessionId": "<session-id>",
        "mode": "queue",
        "content": [{"type": "text", "text": "..."}],
        "clientTimeZone": "Asia/Shanghai"
      }
    }
  }
}
```

- `requestId` 是客户端生成的 uuid，用于对账
- `mode` 可为 `queue` 或 `steer`
- 成功的 value：`{"accepted": true}`
- 发送成功只是收进 inbox；如果会话正在运行，会在本轮结束后处理。DSH 会话日志会多一条
  `agent/inbox/spliced`，`target: "next-turn"`，inserted 里就是提交的消息。
- Web UI 的 `dsh-client-ui-conversation` 普通发送也是 `mode: "queue"`（见
  `src/client/service.ts` 的 `send()`）。

## 其它

- 认证失败：不带 cookie 的页面请求返回 401；如果域名不在 `trustedHosts` 里是 403（而不是 401）。
- DSH 网关不验证 native 客户端的 `Origin`（我们根本没带）；这是我们在本机直连 HTTP 测试时
  观察到的。浏览器场景仍然有原来的 Sec-Fetch-Site/Origin 检查，别把原生端的结论混过去。
- 聊天页现在的刷新方式是每 2.5 秒调 `session/list` + `session/page`，没有使用
  `session/follow` 的 WebSocket 流；以后可以做增量订阅。
