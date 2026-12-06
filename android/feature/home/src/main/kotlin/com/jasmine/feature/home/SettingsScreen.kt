package com.jasmine.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.NavigationStyle

/** 菜单卡片的细描边宽度，与参考工程的设置卡片一致。 */
private val CardBorderWidth = 1.dp

/** 设置页内部的子页面。 */
internal enum class SettingsPage { MENU, PROVIDER, APPEARANCE, LANGUAGE, NAVIGATION_STYLE }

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
    onSelectAppTheme: (AppTheme) -> Unit,
    onSelectAppLanguage: (AppLanguage) -> Unit,
    onDismissError: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.MENU) }
    // 子页面回菜单，菜单退出设置；系统返回键与悬浮按钮走同一条路径。
    val onUp: () -> Unit = { if (page == SettingsPage.MENU) onBack() else page = SettingsPage.MENU }

    BackHandler(onBack = onUp)

    Surface(
        modifier = Modifier.fillMaxSize(),
        // 页面底色与主题一致，卡片才像浮在页面上
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                when (page) {
                    SettingsPage.MENU -> SettingsMenuPage(
                        state = state,
                        onOpenProvider = { page = SettingsPage.PROVIDER },
                        onOpenAppearance = { page = SettingsPage.APPEARANCE },
                        onOpenLanguage = { page = SettingsPage.LANGUAGE },
                        onOpenNavigation = { page = SettingsPage.NAVIGATION_STYLE },
                    )

                    SettingsPage.PROVIDER -> ProviderSettingsPage(
                        state = state,
                        onSave = onSaveSettings,
                        onDismissError = onDismissError,
                    )

                    SettingsPage.APPEARANCE -> AppearancePage(
                        theme = state.appTheme,
                        onSelect = onSelectAppTheme,
                    )

                    SettingsPage.LANGUAGE -> LanguagePage(
                        language = state.appLanguage,
                        onSelect = onSelectAppLanguage,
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
                        contentDescription = stringResource(R.string.settings_back),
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
    onOpenAppearance: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenNavigation: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.settings_title))
        Column(
            // 卡片与页头之间留出呼吸空间，不要贴在一起
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsMenuRow(
                title = stringResource(R.string.settings_provider),
                subtitle = if (state.settingsConfigured) {
                    stringResource(
                        R.string.settings_provider_configured,
                        state.settings?.model.orEmpty(),
                    )
                } else {
                    stringResource(R.string.settings_provider_unconfigured)
                },
                onClick = onOpenProvider,
            )
            SettingsMenuRow(
                title = stringResource(R.string.settings_appearance),
                subtitle = stringResource(state.appTheme.titleRes()),
                onClick = onOpenAppearance,
            )
            SettingsMenuRow(
                title = stringResource(R.string.settings_language),
                subtitle = stringResource(state.appLanguage.titleRes()),
                onClick = onOpenLanguage,
            )
            SettingsMenuRow(
                title = stringResource(R.string.settings_navigation_style),
                subtitle = stringResource(state.navigationStyle.titleRes()),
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
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(CardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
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
        SettingsHeader(title = stringResource(R.string.settings_provider))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = stringResource(R.string.settings_credentials_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text(stringResource(R.string.settings_endpoint_label)) },
                singleLine = true,
                enabled = !state.isSavingSettings,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(stringResource(R.string.settings_model_label)) },
                singleLine = true,
                enabled = !state.isSavingSettings,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(stringResource(R.string.settings_api_key_label)) },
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
                Text(
                    stringResource(
                        if (state.isSavingSettings) R.string.settings_saving
                        else R.string.settings_save,
                    ),
                )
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
                    TextButton(onClick = onDismissError) {
                        Text(stringResource(R.string.settings_acknowledge))
                    }
                }
            }
        }
    }
}

/** 外观：跟随系统 / 浅色 / 深色，选中即生效并保存。 */
@Composable
private fun AppearancePage(
    theme: AppTheme,
    onSelect: (AppTheme) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.settings_appearance))
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppTheme.entries.forEach { option ->
                SettingsOptionRow(
                    title = stringResource(option.titleRes()),
                    description = stringResource(option.descRes()),
                    selected = option == theme,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

/** 语言：跟随系统 / 中文 / English，选中后 Activity 重建并换文案。 */
@Composable
private fun LanguagePage(
    language: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.settings_language))
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppLanguage.entries.forEach { option ->
                SettingsOptionRow(
                    title = stringResource(option.titleRes()),
                    description = stringResource(option.descRes()),
                    selected = option == language,
                    onClick = { onSelect(option) },
                )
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
        SettingsHeader(title = stringResource(R.string.settings_navigation_style))
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NavigationStyle.entries.forEach { option ->
                SettingsOptionRow(
                    title = stringResource(option.titleRes()),
                    description = stringResource(option.descRes()),
                    selected = option == style,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun SettingsOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = CardBorderWidth,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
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
                        contentDescription = stringResource(R.string.settings_selected),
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

@StringRes
internal fun AppTheme.titleRes(): Int = when (this) {
    AppTheme.SYSTEM -> R.string.settings_theme_system
    AppTheme.LIGHT -> R.string.settings_theme_light
    AppTheme.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun AppTheme.descRes(): Int = when (this) {
    AppTheme.SYSTEM -> R.string.settings_theme_system_desc
    AppTheme.LIGHT -> R.string.settings_theme_light_desc
    AppTheme.DARK -> R.string.settings_theme_dark_desc
}

@StringRes
internal fun AppLanguage.titleRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.CHINESE -> R.string.settings_language_chinese
    AppLanguage.ENGLISH -> R.string.settings_language_english
}

@StringRes
private fun AppLanguage.descRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system_desc
    AppLanguage.CHINESE -> R.string.settings_language_chinese_desc
    AppLanguage.ENGLISH -> R.string.settings_language_english_desc
}

@StringRes
internal fun NavigationStyle.titleRes(): Int = when (this) {
    NavigationStyle.SPRING -> R.string.settings_nav_spring
    NavigationStyle.LIQUID -> R.string.settings_nav_liquid
}

@StringRes
private fun NavigationStyle.descRes(): Int = when (this) {
    NavigationStyle.SPRING -> R.string.settings_nav_spring_desc
    NavigationStyle.LIQUID -> R.string.settings_nav_liquid_desc
}
