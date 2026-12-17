package com.dshmobile.app.ui

import android.net.Uri
import android.view.ViewGroup
import android.app.Activity
import android.widget.Toast
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.ValueCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dshmobile.app.DshViewModel
import com.dshmobile.app.ImageImportNormalizer
import com.dshmobile.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WEB_HEIGHT_FIX =
    """(function(){
      var tries=0,timer=setInterval(function(){
        var r=document.getElementById('root'),txt=document.body?document.body.innerText:'';
        if(r&&r.childElementCount>0&&txt.length>20){
          clearInterval(timer);
          setTimeout(function(){
            var full=window.innerHeight,floor=full;
            function write(h){var px=h+'px';
              document.documentElement.style.setProperty('height',px,'important');
              document.body.style.setProperty('height',px,'important');
              document.getElementById('root').style.setProperty('height',px,'important');
              document.getElementById('root').style.setProperty('width','100%','important');
            }
            write(full);
            window.addEventListener('resize',function(){
              var h=window.innerHeight;
              if(h>=full-1){full=h;floor=h;write(h);return;}
              if(h<floor){floor=h;write(h);}
            });
          },350);
        } else if(++tries>150){clearInterval(timer)}
      },200)
    })()"""

/** Keep the DSH composer focused after Enter (send), like the WeChat/QQ composer. */
private const val WEB_KEEP_FOCUS_JS =
    """(function(){if(window.__dshMobileKeepFocus)return;window.__dshMobileKeepFocus=true;window.addEventListener('keydown',function(e){if(e.key==='Enter'&&!e.shiftKey){setTimeout(function(){var c=document.querySelector('[contenteditable=true]');if(c)c.focus()},250)}},true)})()"""

/**
 * The full DSH Web UI in a WebView. It intentionally uses DSH's own plugin
 * slots and responsive styles so plugins that add sidebar entries, settings
 * pages or composer tools show up on the phone automatically.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DshWebScreen(vm: DshViewModel) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    BackHandler {
        when {
            webView?.canGoBack() == true -> webView?.goBack()
            context is Activity -> context.finish()
        }
    }
    var pageError by remember { mutableStateOf<String?>(null) }
    val pendingFile = remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val deliver: (List<Uri>) -> Unit = { uris ->
        scope.launch {
            val normalized = withContext(Dispatchers.IO) {
                ImageImportNormalizer.normalize(context, uris)
            }
            if (normalized.converted > 0) {
                Toast.makeText(
                    context,
                    "已将 ${normalized.converted} 张图片转换为 DSH 支持的格式",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            if (normalized.failed > 0) {
                Toast.makeText(
                    context,
                    "${normalized.failed} 张图片无法转换，已跳过",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            pendingFile.value?.onReceiveValue(normalized.uris.toTypedArray())
            pendingFile.value = null
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { uris -> deliver(uris) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> deliver(uris) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.cover_art),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "DSHM",
                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "DeepSeek Harness 手机版",
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { webView?.reload() }) { Text("刷新") }
                },
            )
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).imePadding()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        // Crucial for DSH's mobile breakpoints: without wide viewport the
                        // page is laid out at the ~980px desktop width and then squeezed.
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        settings.displayZoomControls = false
                        settings.textZoom = 100
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        setBackgroundColor(0xFFFFFFFF.toInt())

                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                pageError = null
                                fun metrics(v: WebView) {
                                    v.evaluateJavascript(
                                        "JSON.stringify({w:innerWidth,h:innerHeight,dw:document.documentElement.scrollWidth,dh:document.documentElement.clientHeight,body:document.body?document.body.scrollHeight:0,root:(document.getElementById('root')||{}).clientHeight||0})",
                                    ) { result -> Log.d("DSH_WEB", "metrics=$result url=$url") }
                                }
                                if (view != null) metrics(view)
                                view?.evaluateJavascript(WEB_HEIGHT_FIX, null)
                                view?.evaluateJavascript(WEB_KEEP_FOCUS_JS, null)
                                view?.postDelayed({
                                    metrics(view)
                                }, 1500)
                                view?.postDelayed({ metrics(view) }, 5000)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    pageError = error?.description?.toString() ?: "网页加载失败"
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?,
                            ): Boolean {
                                if (filePathCallback == null) return false
                                pendingFile.value?.onReceiveValue(emptyArray())
                                pendingFile.value = filePathCallback
                                showAttachmentSheet = true
                                return true
                            }
                        }

                        setOnLongClickListener { true }

                        val base = vm.webBaseUrl
                        CookieManager.getInstance().setAcceptCookie(true)
                        vm.webCookies().forEach { cookie ->
                            CookieManager.getInstance().setCookie(base, cookie)
                        }
                        CookieManager.getInstance().flush()
                        Log.d("DSH_WEB", "cookies=${vm.webCookies().size} base=$base")
                        loadUrl(base)
                        webView = this
                    }
                },
                update = { webView = it },
            )

            if (pageError != null) {
                androidx.compose.material3.Text(
                    text = pageError.orEmpty(),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (showAttachmentSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showAttachmentSheet = false
                pendingFile.value?.onReceiveValue(emptyArray())
                pendingFile.value = null
            },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text("添加照片或文件", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = {
                        showAttachmentSheet = false
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("从相册选择照片") }
                TextButton(
                    onClick = {
                        showAttachmentSheet = false
                        filePicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("选择文件") }
                TextButton(
                    onClick = {
                        showAttachmentSheet = false
                        pendingFile.value?.onReceiveValue(emptyArray())
                        pendingFile.value = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("取消") }
            }
        }
    }
}
