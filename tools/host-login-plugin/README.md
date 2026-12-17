# Host login-link helper（可选）

一个很小的 DSH Cordis 插件，用来从 DSH Desktop Host 内部取得**带启动 token 的登录链接**，
写到本机：

```
/tmp/dsh-mobile-host-login.json   (mode 0600)
```

它做两件事：

1. 注册 `webApp`、`webServer` 注入。
2. 通过 DSH 自己的 `webserver/entry-url` 事件和 `webApp.getAdvertisedUrl()` 拿到 entry URL。

**输出文件包含 token，等于电脑 DSH 的访问凭证。不要提交、不要粘贴到公开的地方、不要截图分享。**
用完可以删除文件。DSH Host 重启后 token 可能失效。

### 关于热重载

早期版本在 `apply` 里 `await loader`，热重载时会互相等待造成 Host 卡住。现在的版本只用
`setTimeout` 延迟取链接（500ms 重试、最多 30 次），没有 await loader。注释里也写了原因。

### 安装

这是给本机开发辅助用的 Cordis bundle，文档结构可对照 DSH 的 Cordis patch 格式：
`package.json` 里的 `dsh.bundle.patch` 指向 `cordis.patch.yml`。
请按你的 DSH profile 的插件管理方式安装，不要提交自己 profile 里带 domain 的配置。

这个插件不再修改 `trustedHosts`。如果你要让 Tailscale Serve 的域名访问 Host，请把
`<tailnet-host>` 加进 DSH 桌面的 `connection.config.trustedHosts`。
