package com.jasmine.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jasmine.core.designsystem.JasmineTheme
import com.jasmine.core.designsystem.floating.FloatingActionBadge
import com.jasmine.core.designsystem.floating.FloatingActionItem
import com.jasmine.core.designsystem.floating.FloatingTopBar
import com.jasmine.core.designsystem.floating.FloatingTopBarStyle
import com.jasmine.core.ui.asString

@Composable
internal fun HomeScreenContent(
    state: HomeUiState,
    onSend: (String) -> Unit,
    onSaveSettings: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
    onRecoverBlockedActions: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (state.effectRecoveryRequired) {
                RecoveryBanner(onRecoverBlockedActions)
            }
            ChatContent(
                state = state,
                listState = listState,
                onSend = onSend,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        }
        val floatingStyle = FloatingTopBarStyle(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            elevation = 6.dp,
        )

        // 两个独立实例：左侧新建、右侧设置。单操作项渲染为圆形悬浮按钮。
        FloatingTopBar(
            items = listOf(
                FloatingActionItem(
                    id = "new-conversation",
                    contentDescription = "新对话",
                    icon = Icons.Filled.Add,
                    onClick = onClearConversation,
                ),
            ),
            modifier = Modifier.align(Alignment.TopStart),
            style = floatingStyle,
        )

        FloatingTopBar(
            items = listOf(
                FloatingActionItem(
                    id = "settings",
                    contentDescription = "设置",
                    icon = Icons.Filled.Settings,
                    onClick = onOpenSettings,
                    badge = if (!state.settingsConfigured) FloatingActionBadge() else null,
                ),
            ),
            modifier = Modifier.align(Alignment.TopEnd),
            style = floatingStyle,
        )

        if (state.isSettingsDialogVisible) {
            SettingsOverlay(
                state = state,
                onSave = onSaveSettings,
                onDismiss = onDismissSettings,
            )
        }

        state.error?.let { error ->
            ErrorBanner(
                message = error.toHomeUiText().asString(context),
                onDismiss = onDismissError,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** 顶部悬浮栏占用的高度：topMargin 6dp + containerHeight 44dp，再留 6dp 呼吸空间。 */
private val ChatTopBand = 56.dp

@Composable
private fun ChatContent(
    state: HomeUiState,
    listState: LazyListState,
    onSend: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 聊天区铺满整屏，不预留标题栏：悬浮胶囊是独立浮层，盖在内容之上。
    val imeInsets = WindowInsets.ime
    val navigationBarInsets = WindowInsets.navigationBars
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        if (state.messages.isEmpty()) {
            EmptyConversation(
                configured = state.settingsConfigured,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
            )
        }

        // 键盘弹出时整块内容（记录 + 输入框）向上平移键盘高度：底部贴着键盘顶，
        // 最新一条消息随内容区底边一起上移；不滚动列表、不改动滚动位置。
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(navigationBarInsets.only(WindowInsetsSides.Bottom))
                .offset {
                    val lift = imeInsets.getBottom(this) - navigationBarInsets.getBottom(this)
                    IntOffset(0, -lift.coerceAtLeast(0))
                },
        ) {
            if (state.messages.isEmpty()) {
                Spacer(Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    // 顶部留出悬浮胶囊的高度，让第一条消息从按钮下方开始；滚动后内容自然从胶囊下面穿过。
                    contentPadding = PaddingValues(top = ChatTopBand, bottom = 12.dp, start = 20.dp, end = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(state.messages) { message ->
                        MessageRow(message)
                    }
                }
            }

            Composer(state = state, onSend = onSend)
        }
    }
}

@Composable
private fun EmptyConversation(
    configured: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "开始和茉莉聊天",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = if (configured) {
                "输入问题，茉莉会记住本次会话的上下文"
            } else {
                "点右上角设置，填写接口地址、模型与 API Key"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (!configured) {
            TextButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 8.dp)) {
                Text("去设置")
            }
        }
    }
}

@Composable
private fun MessageRow(message: HomeMessageUi) {
    val isUser = message.role == HomeMessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        if (isUser) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.widthIn(max = 320.dp),
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        } else {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun Composer(
    state: HomeUiState,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                enabled = !state.isSending,
                maxLines = 5,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                decorationBox = { innerTextField ->
                    Box {
                        if (draft.isEmpty()) {
                            Text(
                                text = if (state.settingsConfigured) "给茉莉发消息" else "请先完成模型设置",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            FilledIconButton(
                onClick = {
                    val text = draft
                    draft = ""
                    onSend(text)
                },
                enabled = draft.isNotBlank() && !state.isSending,
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(40.dp),
            ) {
                if (state.isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsOverlay(
    state: HomeUiState,
    onSave: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            SettingsPanel(state = state, onSave = onSave, onDismiss = onDismiss)
        }
        state.error?.let { error ->
            Text(
                text = error.toHomeUiText().asString(context),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
            )
        }
    }
}

@Composable
private fun SettingsPanel(
    state: HomeUiState,
    onSave: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var baseUrl by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }

    Column(Modifier.padding(24.dp)) {
        Text("连接模型", style = MaterialTheme.typography.titleLarge)
        Text(
            "配置只保存在本机，不随安装包分发",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("接口地址（baseUrl）") },
            singleLine = true,
            enabled = !state.isSavingSettings,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("模型名") },
            singleLine = true,
            enabled = !state.isSavingSettings,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            singleLine = true,
            enabled = !state.isSavingSettings,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismiss, enabled = !state.isSavingSettings) {
                Text("取消")
            }
            TextButton(
                onClick = { onSave(baseUrl, model, apiKey) },
                enabled = !state.isSavingSettings &&
                    baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank(),
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Text(if (state.isSavingSettings) "正在保存" else "保存并开始")
            }
        }
    }
}

@Composable
private fun RecoveryBanner(onRecover: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(top = ChatTopBand),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "动作队列需要恢复，请先处理已排队动作",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRecover) { Text("恢复动作队列") }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    }
}

@Preview
@Composable
private fun HomeContentPreview() {
    JasmineTheme {
        HomeScreenContent(
            state = HomeUiState(
                settingsConfigured = true,
                messages = listOf(
                    HomeMessageUi(HomeMessageRole.USER, "介绍一下你自己"),
                    HomeMessageUi(HomeMessageRole.ASSISTANT, "我是茉莉，一个简洁的助手。"),
                ),
            ),
            onSend = {},
            onSaveSettings = { _, _, _ -> },
            onOpenSettings = {},
            onDismissSettings = {},
            onClearConversation = {},
            onDismissError = {},
            onRecoverBlockedActions = {},
        )
    }
}
