# 输入框旁两个下拉菜单「打开又被折叠」修复

日期：2026-12-17 · 版本：v1.11（versionCode 12）

## 症状

主界面输入框 `＋` 旁边两个下拉按钮（Access mode / Select model）点了以后，
菜单看似打开（chevron 变成 ⌃、DOM 里也有 Read Only / Workspace Write / Full access 等选项），
但视觉上被压成输入框上方一条约 8px 的横条，内容全被裁掉。

## 根因

`100dvh` / `100vh` 在这个 WebView 里等于 **0**（`innerHeight` 却是 782）：

- `matchMedia("(min-height:700px)").matches === false`，`matchMedia("(max-height:1px)").matches === true`
- 在 DOM 里创建 `height:100dvh` 的 div，`getBoundingClientRect().height === 0`
- 菜单的 CSS 是 `max-height: calc(100dvh - 12px - max(12px, var(--dsh-frame-overlay-top,12px)))`
  → 算出负数被 clamp 成 `max-height: 0px` → 菜单高度只剩 8px。

为什么 viewport 单位是 0：Compose `AndroidView` 里 `WebView(ctx)` 创建时**没有显式 layoutParams**。
Chromium 初始布局时把 viewport 尺寸算成 0（innerHeight 之后正常，但 vh/dvh 单位已被锁成 0）。

## 修复（`ui/DshWebScreen.kt`）

在 AndroidView 的 `factory` 里、WebView 创建后立即显式设置：

```kotlin
import android.view.ViewGroup

factory = { ctx ->
    WebView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        ...
    }
}
```

## 验证数据

| 项目 | 修复前 | 修复后 |
|---|---|---|
| 100dvh (div height) | 0 | 782.095 |
| Access menu `max-height` | 0px | 758px |
| Access menu 高度 | 8px | 110px（三行选项完整可见） |
| Select model 菜单 | 折叠 | 正常（Model / Effort / Agent teamwork） |

回归 v1.10：点输入框后 `innerHeight` 仍 782 → 445，`100dvh` 随之为 445.33，`mInputShown=true`。

**不要删掉 WebView 的 layoutParams；不要只用 CSS 补 `max-height` 绕过（那是治标）。**
