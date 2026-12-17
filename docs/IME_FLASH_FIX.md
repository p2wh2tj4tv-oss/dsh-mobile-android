# 回车/候选词「闪框」修复（已解决）

日期：2026-12-17 · 版本：v1.10（versionCode 11） · 用户确认「不闪框了」

**以后不要回退 v1.10 的 imePadding + 高度锁，也不要把 250ms focus 改成 25ms 轮询（v1.7 试过，无效）。**

## 症状

中文输入法打字时，按回车**确认候选词**的那一刻，整列输入框上下跳一下（用户叫「闪框」）。
不是发送后键盘收起的问题（v1.7 改 250ms → 25ms 轮询没用）。

## 根因（实测数据）

Android 16 edge-to-edge 下，manifest 的 `adjustResize` **没有让 WebView 随软键盘缩小**：

- Gboard 弹出前后，`window.innerHeight` 都是 **782**、`visualViewport.height` 也 782。
- 页面其实是在 782px 的全屏 viewport 里，靠**自动滚动**来露出输入框。
- 候选栏出现/收起时键盘可用高度变了，浏览器自动滚动的位置跟着跳 → 输入框整列晃一下。
- v1.8 的高度锁当时没触发，因为 `innerHeight` 根本没变。

## 最终修法（都在 `ui/DshWebScreen.kt`）

1. **给 WebView 容器加 `Modifier.imePadding()`**（Scaffold 的 Box）：
   ```kotlin
   import androidx.compose.foundation.layout.imePadding
   Box(Modifier.fillMaxSize().padding(inner).imePadding()) { AndroidView(...) }
   ```
   键盘弹出后 `innerHeight` 真正从 **782 → 445**（这台模拟器）。
2. **高度锁（`WEB_HEIGHT_FIX`）**：键盘打开时只跟随「变高缩小」，不跟随「候选栏收起变大」立刻恢复：
   ```js
   var full=window.innerHeight, floor=full;
   function write(h){ /* set html/body/#root height = h px !important */ }
   write(full);
   window.addEventListener('resize',function(){
     var h=window.innerHeight;
     if(h>=full-1){ full=h; floor=h; write(h); return; } // 键盘真正关闭 → 恢复全高
     if(h<floor){ floor=h; write(h); }                     // 只跟变高缩
   });
   ```
   实测：键盘打开 445 → CDP 把 viewport 485 模拟候选栏收起时，`innerHeight=480` 但 **root 仍 445**，页面不重排；键盘关闭后 h/root 回 782。
3. **保留 v1.4 的 250ms 单次 refocus**（`WEB_KEEP_FOCUS_JS`）：
   回车后 `setTimeout(()=>document.querySelector('[contenteditable=true]').focus(), 250)`。

## 验证步骤

1. 打开会话，点输入框：`innerHeight` 应从 782 变 445，输入框在键盘上方。
2. CDP `Emulation.setDeviceMetricsOverride(height:480)` 模拟候选栏收起：`innerHeight` 480，但 `#root.style.height` 仍 `445px`。
3. 隐藏键盘：`innerHeight` 和 root 回 782。
4. 中文输入法候选词回车后不再跳。

## 未采用的错误方向（别重复）

- v1.7：把 250ms refocus 改成 keydown 时立刻 + 25ms 轮询 → 用户说仍闪。
- v1.8：在 innerHeight 不变的前提下加高度锁 → 没触发，用户说仍闪。
- v1.9：仅回退 focus 逻辑到 v1.4 → 仍闪（此时还没有 imePadding）。
