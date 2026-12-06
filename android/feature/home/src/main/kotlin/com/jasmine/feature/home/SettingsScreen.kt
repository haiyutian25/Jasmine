package com.jasmine.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.jasmine.core.designsystem.floating.FloatingActionItem
import com.jasmine.core.designsystem.floating.FloatingTopBar
import com.jasmine.core.ui.asString
import com.jasmine.domain.model.NavigationStyle

/** 设置页内部的子页面。 */
internal enum class SettingsPage { MENU, PROVIDER, NAVIGATION_STYLE }

/**
 * 设置：一个菜单页 + 每个功能一个子页面。
 *
 * 页面盖在聊天页之上而不是替换它，所以返回时草稿、滚动位置都还在。
 * 系统返回键先在子页面之间回退，再关闭设置。
 */
@Composable
internal fun SettingsRoute(
    state: HomeUiState,
    onBack: () -> Unit,
    onSaveSettings: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onSelectNavigationStyle: (NavigationStyle) -> Unit,
    onDismissError: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.MENU) }
    // 子页面回菜单，菜单退出设置；系统返回键与悬浮按钮走同一条路径。
    val onUp: () -> Unit = { if (page == SettingsPage.MENU) onBack() else page = SettingsPage.MENU }

    BackHandler(onBack = onUp)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                when (page) {
                    SettingsPage.MENU -> SettingsMenuPage(
                        state = state,
                        onOpenProvider = { page = SettingsPage.PROVIDER },
                        onOpenNavigation = { page = SettingsPage.NAVIGATION_STYLE },
                    )

                    SettingsPage.PROVIDER -> ProviderSettingsPage(
                        state = state,
                        onSave = onSaveSettings,
                        onDismissError = onDismissError,
                    )

                    SettingsPage.NAVIGATION_STYLE -> NavigationStylePage(
                        style = state.navigationStyle,
                        onSelect = onSelectNavigationStyle,
                    )
                }
            }

            // 与主界面右上角设置按钮同款的独立浮层：只上报点击，返回哪一页由本页决定。
            FloatingTopBar(
                items = listOf(
                    FloatingActionItem(
                        id = "settings-back",
                        contentDescription = "返回",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        onClick = onUp,
                    ),
                ),
                modifier = Modifier.align(Alignment.TopEnd),
                style = surfaceFloatingStyle(),
            )
        }
    }
}

/** 菜单页：功能分组，每项进一个子页面。 */
@Composable
private fun SettingsMenuPage(
    state: HomeUiState,
    onOpenProvider: () -> Unit,
    onOpenNavigation: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = "设置")
        Column(
            // 卡片与页头之间留出呼吸空间，不要贴在一起
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsMenuRow(
                title = "供应商设置",
                subtitle = if (state.settingsConfigured) {
                    "${state.settings?.model.orEmpty()} · 接口已配置"
                } else {
                    "未配置，填写接口地址、模型与密钥"
                },
                onClick = onOpenProvider,
            )
            SettingsMenuRow(
                title = "导航样式",
                subtitle = state.navigationStyle.label(),
                onClick = onOpenNavigation,
            )
        }
    }
}

@Composable
private fun SettingsMenuRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 供应商设置：接口地址、模型名、API Key。已保存的值会回填。 */
@Composable
private fun ProviderSettingsPage(
    state: HomeUiState,
    onSave: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onDismissError: () -> Unit,
) {
    var baseUrl by rememberSaveable(state.settings?.baseUrl) {
        mutableStateOf(state.settings?.baseUrl.orEmpty())
    }
    var model by rememberSaveable(state.settings?.model) {
        mutableStateOf(state.settings?.model.orEmpty())
    }
    var apiKey by rememberSaveable(state.settings?.apiKey) {
        mutableStateOf(state.settings?.apiKey.orEmpty())
    }
    val canSave = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank() &&
        !state.isSavingSettings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        SettingsHeader(title = "供应商设置")
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = "配置只保存在本机，不随安装包分发",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("接口地址（baseUrl）") },
                singleLine = true,
                enabled = !state.isSavingSettings,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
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
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Button(
                onClick = { onSave(baseUrl, model, apiKey) },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            ) {
                Text(if (state.isSavingSettings) "正在保存" else "保存并开始")
            }
            state.error?.let { error ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = error.toHomeUiText().asString(LocalContext.current),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismissError) { Text("知道了") }
                }
            }
        }
    }
}

/** 导航样式：选中即生效并保存。 */
@Composable
private fun NavigationStylePage(
    style: NavigationStyle,
    onSelect: (NavigationStyle) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = "导航样式")
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NavigationStyle.entries.forEach { option ->
                NavigationStyleRow(
                    option = option,
                    selected = option == style,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun NavigationStyleRow(
    option: NavigationStyle,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = option.label(), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = option.description(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "已选中",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                // 未选中时占同宽，避免文字换行位置跳动
                Box(Modifier.width(24.dp))
            }
        }
    }
}

@Composable
private fun SettingsHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        // 右侧留出悬浮返回按钮的位置
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 76.dp, top = 14.dp, bottom = 10.dp),
    )
}

internal fun NavigationStyle.label(): String = when (this) {
    NavigationStyle.SPRING -> "圆形指示器"
    NavigationStyle.LIQUID -> "液体凸起"
}

private fun NavigationStyle.description(): String = when (this) {
    NavigationStyle.SPRING -> "选中项由圆形高亮弹簧式移动，视觉更稳（默认）"
    NavigationStyle.LIQUID -> "选中项由液体拉伸的凸起标记，更活泼"
}
