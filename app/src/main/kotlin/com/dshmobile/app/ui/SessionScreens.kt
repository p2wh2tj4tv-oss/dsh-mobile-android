package com.dshmobile.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dshmobile.app.ChatMessage
import com.dshmobile.app.DshViewModel
import com.dshmobile.app.R
import com.dshmobile.app.SessionInfo
import com.dshmobile.app.pathLeaf
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionListScreen(vm: DshViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var workspace by rememberSaveable { mutableStateOf<String?>(null) }
    var pickWorkspace by remember { mutableStateOf(false) }
    val workspaces = vm.sessions.mapNotNull { it.cwd }.distinct()
    val selectedWorkspace = workspace?.takeIf { it in workspaces }
    val queryText = query.trim()
    val visible = vm.sessions.filter { session ->
        (selectedWorkspace == null || session.cwd == selectedWorkspace) &&
            (queryText.isEmpty() ||
                session.title.contains(queryText, ignoreCase = true) ||
                session.cwd?.contains(queryText, ignoreCase = true) == true)
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(5000)
            vm.refreshSessions(silent = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("DSHM", fontWeight = FontWeight.Bold)
                        Text(
                            "DeepSeek Harness 手机版",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                actions = {
                    TextButton(onClick = vm::openWeb) { Text("完整版") }
                    TextButton(onClick = { vm.refreshSessions() }) { Text("刷新") }
                    TextButton(onClick = vm::openConnect) { Text("连接") }
                },
            )
        },
    ) { inner ->
        if (pickWorkspace) {
            AlertDialog(
                onDismissRequest = { pickWorkspace = false },
                title = { Text("开始新会话") },
                text = {
                    Column {
                        Text("选一个工作区", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        workspaces.forEach { cwd ->
                            TextButton(onClick = {
                                pickWorkspace = false
                                vm.createSession(cwd)
                            }) {
                                Text(cwd, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { pickWorkspace = false }) { Text("取消") }
                },
            )
        }
        Box(Modifier.fillMaxSize().padding(inner)) {
            when {
                vm.sessionsLoading && vm.sessions.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                vm.sessionsError != null && vm.sessions.isEmpty() -> {
                    MessageBox(vm.sessionsError.orEmpty(), "重试") { vm.refreshSessions() }
                }
                vm.sessions.isEmpty() -> {
                    MessageBox("还没有会话。在电脑上有一个 DSH 会话后，这里就会出现。", "刷新") {
                        vm.refreshSessions()
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (vm.sessionsError != null) {
                            item { ErrorLine(vm.sessionsError.orEmpty()) }
                        }
                        item { CoverHero() }
                        item {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                placeholder = { Text("搜索会话") },
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = selectedWorkspace == null,
                                    onClick = { workspace = null },
                                    label = { Text("全部") },
                                )
                                workspaces.forEach { cwd ->
                                    FilterChip(
                                        selected = selectedWorkspace == cwd,
                                        onClick = { workspace = if (workspace == cwd) null else cwd },
                                        label = { Text(pathLeaf(cwd).orEmpty()) },
                                    )
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${visible.size} 个会话",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        when {
                                            workspaces.size == 1 -> vm.createSession(workspaces.first())
                                            workspaces.isNotEmpty() -> pickWorkspace = true
                                        }
                                    },
                                    enabled = workspaces.isNotEmpty() && !vm.creating,
                                ) {
                                    Text(if (vm.creating) "正在新建…" else "＋ 新会话")
                                }
                            }
                        }
                        if (vm.createError != null) {
                            item { ErrorLine(vm.createError.orEmpty()) }
                        }
                        if (visible.isEmpty()) {
                            item {
                                Text(
                                    "没有匹配的会话",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 24.dp),
                                )
                            }
                        }
                        items(visible, key = { it.id }) { session ->
                            SessionCard(session) { vm.openSession(session) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverHero() {
    Column {
        Image(
            painter = painterResource(R.drawable.cover_art),
            contentDescription = "DSHM 封面",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(20.dp)),
        )
        Spacer(Modifier.height(10.dp))
        Text("DSHM", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "DeepSeek Harness 手机版",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SessionCard(session: SessionInfo, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (session.running) {
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "正在运行",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val meta = listOfNotNull(
                    pathLeaf(session.cwd),
                    timeLabel(session.updatedAt),
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text("›", fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorLine(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

@Composable
private fun MessageBox(text: String, action: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Button(onClick = onClick) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: DshViewModel) {
    BackHandler { vm.backToSessions() }
    val listState = rememberLazyListState()
    val messageCount = vm.messages.size

    LaunchedEffect(messageCount) {
        if (messageCount > 0) {
            delay(80)
            val last = listState.layoutInfo.totalItemsCount - 1
            if (last >= 0) listState.animateScrollToItem(last)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    TextButton(onClick = vm::backToSessions) { Text("←", fontSize = 22.sp) }
                },
                title = {
                    Column {
                        Text(
                            vm.currentSessionTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (vm.running) "正在回复…" else "同一个 DSH 会话",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (vm.running) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    TextButton(onClick = vm::refreshChat) { Text("刷新") }
                },
            )
        },
        bottomBar = { ChatComposer(vm) },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when {
                vm.messagesLoading && vm.messages.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                vm.chatError != null && vm.messages.isEmpty() -> {
                    MessageBox(vm.chatError.orEmpty(), "重试") { vm.refreshChat() }
                }
                vm.messages.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "还没有消息，发一句试试。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize()) {
                        if (vm.chatError != null) {
                            ErrorLine(vm.chatError.orEmpty())
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (vm.chatHasMore) {
                                item {
                                    Text(
                                        "只显示了最近的消息",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            items(vm.messages, key = { it.seq }) { message ->
                                MessageBubble(message)
                            }
                            if (vm.running) {
                                item {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(Modifier.size(8.dp))
                                        Text(
                                            "DSH 正在思考…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (vm.sending) {
                                item { Text("正在发送…", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val fromMe = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (fromMe) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Text(
                text = message.text,
                color = if (fromMe) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun ChatComposer(vm: DshViewModel) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = vm.draft,
                onValueChange = vm::updateDraft,
                modifier = Modifier.weight(1f),
                placeholder = { Text("发消息给 DSH…") },
                maxLines = 6,
                shape = RoundedCornerShape(20.dp),
            )
            Spacer(Modifier.size(8.dp))
            Button(
                onClick = vm::sendMessage,
                enabled = vm.draft.isNotBlank() && !vm.sending,
                modifier = Modifier.height(56.dp),
            ) {
                Text(if (vm.sending) "发送中" else "发送")
            }
        }
    }
}

private fun timeLabel(ms: Long): String {
    if (ms <= 0L) return ""
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        else -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
    }
}
