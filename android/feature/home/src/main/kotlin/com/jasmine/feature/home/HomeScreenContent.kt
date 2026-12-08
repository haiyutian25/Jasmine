package com.jasmine.feature.home

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.jasmine.core.designsystem.JasmineTheme
import com.jasmine.core.designsystem.floating.FloatingActionBadge
import com.jasmine.core.designsystem.floating.FloatingActionItem
import com.jasmine.core.designsystem.floating.FloatingTopBar
import com.jasmine.core.designsystem.floating.FloatingTopBarStyle
import com.jasmine.core.designsystem.floating.nav.FloatingNav
import com.jasmine.core.designsystem.floating.nav.FloatingNavAction
import com.jasmine.core.designsystem.floating.nav.FloatingNavBarStyle
import com.jasmine.core.designsystem.floating.nav.FloatingNavState
import com.jasmine.core.designsystem.floating.nav.FloatingNavStyle
import com.jasmine.core.designsystem.floating.nav.NavIcon
import com.jasmine.core.designsystem.floating.nav.NavIcons
import com.jasmine.core.ui.asString
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.NavigationStyle
import kotlinx.coroutines.delay

/**
 * 底部导航的入口。标签走字符串资源，换语言时跟着变；两个空白页是占位，
 * 等对应功能落地后替换名称与内容。
 */
internal enum class HomeTab(@get:StringRes val labelRes: Int) {
    CHAT(R.string.nav_chat),
    PAGE_TWO(R.string.nav_page_two),
    PAGE_THREE(R.string.nav_page_three),
}

/** 每个入口的图标，取自移植过来的描边图标集。 */
private val HomeTab.icon: NavIcon
    get() = when (this) {
        HomeTab.CHAT -> NavIcons.Home
        HomeTab.PAGE_TWO -> NavIcons.Orders
        HomeTab.PAGE_THREE -> NavIcons.Profile
    }

/** 领域层的样式枚举映射到设计系统。 */
private fun NavigationStyle.toBarStyle(): FloatingNavBarStyle =
    when (this) {
        NavigationStyle.SPRING -> FloatingNavBarStyle.SPRING
        NavigationStyle.LIQUID -> FloatingNavBarStyle.LIQUID
    }

/** 展开后无操作自动收起的时长。 */
private const val AUTO_FOLD_MILLIS = 5_000L

/** 顶部悬浮按钮的统一外观：浅色面板 + 轻阴影，聊天页与设置页共用。 */
@Composable
internal fun surfaceFloatingStyle(): FloatingTopBarStyle = FloatingTopBarStyle(
    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    contentColor = MaterialTheme.colorScheme.onSurface,
    elevation = 6.dp,
)

@Composable
internal fun HomeScreenContent(
    state: HomeUiState,
    onSend: (String) -> Unit,
    onSaveSettings: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onSelectNavigationStyle: (NavigationStyle) -> Unit,
    onSelectAppTheme: (AppTheme) -> Unit,
    onSelectAppLanguage: (AppLanguage) -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onInstallUpdate: (String) -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
    onRecoverBlockedActions: () -> Unit,
) {
    val listState = rememberLazyListState()
    // 草稿提升到屏幕层：进设置页时聊天页离开组合，回来时输入内容还在。
    var draft by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(HomeTab.CHAT.ordinal) }
    var navState by remember { mutableStateOf(FloatingNavState()) }
    var navInteractions by remember { mutableIntStateOf(0) }

    // 导航条展开后 5 秒无操作自动收起；条内每次触摸都会重启这个倒计时。
    LaunchedEffect(navState.expanded, navInteractions) {
        if (navState.expanded) {
            delay(AUTO_FOLD_MILLIS)
            navState = navState.fold()
        }
    }

    if (state.isSettingsOpen) {
        SettingsRoute(
            state = state,
            onBack = onDismissSettings,
            onSaveSettings = onSaveSettings,
            onSelectNavigationStyle = onSelectNavigationStyle,
            onSelectAppTheme = onSelectAppTheme,
            onSelectAppLanguage = onSelectAppLanguage,
            onCheckForUpdate = onCheckForUpdate,
            onDownloadUpdate = onDownloadUpdate,
            onCancelUpdateDownload = onCancelUpdateDownload,
            onInstallUpdate = onInstallUpdate,
            onDismissError = onDismissError,
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        when (HomeTab.entries.getOrElse(selectedTab) { HomeTab.CHAT }) {
            HomeTab.CHAT -> ChatTab(
                state = state,
                listState = listState,
                draft = draft,
                onDraftChange = { draft = it },
                onSend = onSend,
                onOpenSettings = onOpenSettings,
                onClearConversation = onClearConversation,
                onDismissError = onDismissError,
                onRecoverBlockedActions = onRecoverBlockedActions,
            )

            HomeTab.PAGE_TWO -> HomePlaceholderPage(titleRes = R.string.nav_page_two)
            HomeTab.PAGE_THREE -> HomePlaceholderPage(titleRes = R.string.nav_page_three)
        }

        // 底部悬浮导航：独立浮层，压在所有页面之上，自己只管绘制与手势上报。
        FloatingNav(
            tabs = HomeTab.entries,
            selectedIndex = selectedTab,
            label = { tab -> stringResource(tab.labelRes) },
            icon = { tab -> tab.icon },
            state = navState,
            style = FloatingNavStyle(barStyle = state.navigationStyle.toBarStyle()),
            onSelect = { index -> selectedTab = index },
            onAction = { action ->
                when (action) {
                    is FloatingNavAction.MetricsChanged ->
                        navState = navState.copy(metrics = action.metrics)

                    is FloatingNavAction.Dragged ->
                        navState = navState.dragged(action.dxPx, action.dyPx)

                    is FloatingNavAction.Released -> navState =
                        if (navState.isTap(action.moved, action.travelledPx)) {
                            navState.open()
                        } else {
                            navState.released(action.moved)
                        }

                    FloatingNavAction.FoldBack -> navState = navState.fold()

                    FloatingNavAction.Interaction -> navInteractions += 1
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 聊天的全部界面：顶部悬浮栏、记录、输入框、设置面板与错误条。
 */
@Composable
private fun ChatTab(
    state: HomeUiState,
    listState: LazyListState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
    onRecoverBlockedActions: () -> Unit,
) {
    val context = LocalContext.current

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (state.effectRecoveryRequired) {
                RecoveryBanner(onRecoverBlockedActions)
            }
            ChatContent(
                state = state,
                listState = listState,
                draft = draft,
                onDraftChange = onDraftChange,
                onSend = onSend,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        }
        val floatingStyle = surfaceFloatingStyle()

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

        state.error?.let { error ->
            ErrorBanner(
                message = error.toHomeUiText().asString(context),
                onDismiss = onDismissError,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** 占位页：等对应功能落地后替换内容。 */
@Composable
private fun HomePlaceholderPage(@StringRes titleRes: Int) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = stringResource(titleRes), style = MaterialTheme.typography.headlineSmall)
        Text(
            text = stringResource(R.string.nav_placeholder_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** 顶部悬浮栏占用的高度：topMargin 6dp + containerHeight 44dp，再留 6dp 呼吸空间。 */
private val ChatTopBand = 56.dp

/** 输入卡的形状与尺寸，取自原型：22dp 圆角、1dp 描边、36dp 发送键、32dp 模型胶囊。 */
private val ComposerCorner = 22.dp
private val ComposerBorderWidth = 1.dp
private val ComposerSendSize = 36.dp
private val ComposerPillHeight = 32.dp
private const val ComposerDisabledAlpha = 0.35f

@Composable
private fun ChatContent(
    state: HomeUiState,
    listState: LazyListState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 聊天区铺满整屏，不预留标题栏：悬浮胶囊是独立浮层，盖在内容之上。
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

        // 键盘弹出时「压缩」而不是「平移」：把键盘高度作为内边距加在整块内容底部，
        // 输入框随之上移贴住键盘顶，聊天区的可视高度变矮，消息本身不会被整体推走。
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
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

            Composer(
                state = state,
                draft = draft,
                onDraftChange = onDraftChange,
                onSend = onSend,
                onOpenSettings = onOpenSettings,
            )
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

/**
 * 输入区：原型是一张圆角卡片——上面写字，下面一行是模型胶囊和圆形发送键，
 * 聚焦时描边换成主题色。@ 引用文件与 / 命令还没有对应能力，先不画那两条菜单。
 */
@Composable
private fun Composer(
    state: HomeUiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    // 光标跟着内容走：多行写满、键盘占掉下半屏时，把输入框带回可见范围
    val bringIntoView = remember { BringIntoViewRequester() }

    Surface(
        shape = RoundedCornerShape(ComposerCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = ComposerBorderWidth,
            color = if (focused) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                // 发送时不禁用输入框：一禁用就会丢焦点、键盘被收起来
                minLines = 2,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(bringIntoView)
                    .onFocusChanged { focused = it.isFocused }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                decorationBox = { innerTextField ->
                    Box {
                        if (draft.isEmpty()) {
                            Text(
                                text = if (state.settingsConfigured) {
                                    "问茉莉任何事"
                                } else {
                                    "请先完成模型设置"
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ComposerModelPill(
                    model = state.settings?.model.orEmpty(),
                    onClick = onOpenSettings,
                )
                ComposerSendButton(
                    sending = state.isSending,
                    enabled = draft.isNotBlank() && !state.isSending,
                    onClick = {
                        onDraftChange("")
                        onSend(draft)
                    },
                )
            }
        }
    }

    // 每次内容变化都把输入框本身带回可见范围：多行写满时不会把正在写的那一行留在视野外
    LaunchedEffect(draft) {
        if (draft.isNotEmpty()) {
            bringIntoView.bringIntoView()
        }
    }
}

/** 左下角的模型胶囊：显示当前用的模型，点一下进供应商设置去换。 */
@Composable
private fun ComposerModelPill(model: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(ComposerBorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(ComposerPillHeight),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = model.ifBlank { stringResource(R.string.settings_provider_unconfigured) },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 190.dp),
            )
        }
    }
}

/** 右侧的圆形发送键：能发时是实心主题色，发不出去时淡下去；生成中换成转圈。 */
@Composable
private fun ComposerSendButton(
    sending: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val sendLabel = "发送"
    Box(
        modifier = Modifier
            .size(ComposerSendSize)
            .clip(CircleShape)
            .background(
                MaterialTheme.colorScheme.primary.copy(
                    alpha = if (enabled || sending) 1f else ComposerDisabledAlpha,
                ),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = sendLabel },
        contentAlignment = Alignment.Center,
    ) {
        if (sending) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Image(
                painter = painterResource(LucideR.drawable.lucide_ic_arrow_up),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.size(20.dp),
            )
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
                settings = ChatSettings(
                    baseUrl = "https://api.openai.com/v1",
                    model = "gpt-4o-mini",
                    apiKey = "sk-preview",
                ),
                messages = listOf(
                    HomeMessageUi(HomeMessageRole.USER, "介绍一下你自己"),
                    HomeMessageUi(HomeMessageRole.ASSISTANT, "我是茉莉，一个简洁的助手。"),
                ),
            ),
            onSend = {},
            onSaveSettings = { _, _, _ -> },
            onOpenSettings = {},
            onDismissSettings = {},
            onSelectNavigationStyle = {},
            onSelectAppTheme = {},
            onSelectAppLanguage = {},
            onCheckForUpdate = {},
            onDownloadUpdate = {},
            onCancelUpdateDownload = {},
            onInstallUpdate = {},
            onClearConversation = {},
            onDismissError = {},
            onRecoverBlockedActions = {},
        )
    }
}
