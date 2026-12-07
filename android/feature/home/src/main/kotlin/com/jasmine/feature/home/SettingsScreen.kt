package com.jasmine.feature.home

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.jasmine.core.designsystem.LocalThemeReveal
import com.jasmine.core.designsystem.floating.FloatingActionItem
import com.jasmine.core.designsystem.floating.FloatingTopBar
import com.jasmine.core.ui.asString
import androidx.compose.ui.res.stringResource
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.NavigationStyle

/** 菜单卡片的细描边宽度，与参考工程的设置卡片一致。 */
private val CardBorderWidth = 1.dp

/** 设置页内部的子页面。 */
internal enum class SettingsPage {
    MENU,
    PROVIDER,
    LANGUAGE,
    NAVIGATION_STYLE,
    UPDATE,
    ABOUT,
}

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
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onInstallUpdate: (String) -> Unit,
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
                        onSelectAppTheme = onSelectAppTheme,
                        onOpenLanguage = { page = SettingsPage.LANGUAGE },
                        onOpenNavigation = { page = SettingsPage.NAVIGATION_STYLE },
                        onOpenUpdate = { page = SettingsPage.UPDATE },
                        onOpenAbout = { page = SettingsPage.ABOUT },
                    )

                    SettingsPage.PROVIDER -> ProviderSettingsPage(
                        state = state,
                        onSave = onSaveSettings,
                        onDismissError = onDismissError,
                    )

                    SettingsPage.LANGUAGE -> LanguagePage(
                        language = state.appLanguage,
                        onSelect = onSelectAppLanguage,
                    )

                    SettingsPage.NAVIGATION_STYLE -> NavigationStylePage(
                        style = state.navigationStyle,
                        onSelect = onSelectNavigationStyle,
                    )

                    SettingsPage.UPDATE -> UpdatePage(
                        check = state.updateCheck,
                        install = state.updateInstall,
                        currentVersion = state.currentVersion,
                        onCheck = onCheckForUpdate,
                        onDownload = onDownloadUpdate,
                        onCancelDownload = onCancelUpdateDownload,
                        onInstall = onInstallUpdate,
                    )

                    SettingsPage.ABOUT -> AboutPage(currentVersion = state.currentVersion)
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

/** 菜单页：颜色模式在最上面直接可点，其余功能各进一个子页面。 */
@Composable
private fun SettingsMenuPage(
    state: HomeUiState,
    onOpenProvider: () -> Unit,
    onSelectAppTheme: (AppTheme) -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenNavigation: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsHeader(title = stringResource(R.string.settings_title))
        Column(
            // 卡片与页头之间留出呼吸空间，不要贴在一起
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 颜色模式不需要进子页面：三张预览直接摊在菜单顶部，看一眼就能选
            Text(
                text = stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
            ThemeModeCard(theme = state.appTheme, onSelect = onSelectAppTheme)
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
                title = stringResource(R.string.settings_language),
                subtitle = stringResource(state.appLanguage.titleRes()),
                onClick = onOpenLanguage,
            )
            SettingsMenuRow(
                title = stringResource(R.string.settings_navigation_style),
                subtitle = stringResource(state.navigationStyle.titleRes()),
                onClick = onOpenNavigation,
            )
            SettingsMenuRow(
                title = stringResource(R.string.settings_update),
                subtitle = stringResource(
                    R.string.settings_update_subtitle,
                    state.currentVersion.ifBlank { "—" },
                ),
                onClick = onOpenUpdate,
            )
            SettingsMenuRow(
                title = stringResource(R.string.settings_about),
                subtitle = stringResource(R.string.settings_about_subtitle),
                onClick = onOpenAbout,
            )
        }
    }
}

/** 三张预览的展示顺序：默认的「跟随系统」在左，然后深色，最后浅色。 */
private val ThemeOptions = listOf(AppTheme.SYSTEM, AppTheme.DARK, AppTheme.LIGHT)

/**
 * 颜色模式卡片：一张大卡片，里面并排三张缩小的界面预览，
 * 选中的那张套一圈主题色的描边，标题也跟着变色。
 */
@Composable
private fun ThemeModeCard(
    theme: AppTheme,
    onSelect: (AppTheme) -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    // 当前屏幕上实际是明是暗：目标明暗和它一样就没有扩散的必要
    val currentDark = theme.isDark(systemDark)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(CardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoonGlyph(
                    tint = MaterialTheme.colorScheme.onSurface,
                    background = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.settings_color_mode),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ThemeOptions.forEach { option ->
                    val optionDark = option.isDark(systemDark)
                    ThemeOptionTile(
                        theme = option,
                        selected = option == theme,
                        switchToDark = optionDark,
                        sameLook = optionDark == currentDark,
                        onClick = { onSelect(option) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 单张预览 + 下方文字；整块（含文字）都是点击区，和图片里的交互一致。 */
@Composable
private fun ThemeOptionTile(
    theme: AppTheme,
    selected: Boolean,
    /** 目标是不是深色：决定扩散是往外长还是往里收。 */
    switchToDark: Boolean,
    /** 目标明暗和现在一样（例如浅色 ↔ 跟随系统且系统也是浅色）：直接换，不播扩散。 */
    sameLook: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reveal = LocalThemeReveal.current
    // 圆形扩散的圆心：这张预览在屏幕上的中心
    var centerInWindow by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable {
                // 已经选中的那张不重复播动画，点了也什么都不用变
                if (selected) return@clickable
                if (reveal == null || sameLook) {
                    onClick()
                } else {
                    // 目标是深色就向外扩，目标是浅色就向内收（和原型同一条规则）
                    reveal.revealFrom(
                        originInWindow = centerInWindow,
                        toDark = switchToDark,
                    ) { onClick() }
                }
            }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PreviewAspectRatio)
                .onGloballyPositioned { centerInWindow = it.boundsInWindow().center }
                // 选中环画在预览外面，中间留一道空隙，预览本身不被压窄
                .border(
                    width = PreviewRingWidth,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    shape = PreviewRingShape,
                )
                .padding(PreviewRingGap)
                .clip(PreviewShape),
        ) {
            ThemePreview(theme = theme, modifier = Modifier.fillMaxSize())
        }
        Text(
            text = stringResource(theme.titleRes()),
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(top = 9.dp),
        )
    }
}

/**
 * 预览里的示意界面：底色、两条灰块、右下角一个色点。
 *
 * 三种模式画的是同一张图的三套配色，所以浅色/深色用固定值——
 * 它们预览的正是"另一种模式"，不能跟着当前主题走。
 */
@Composable
private fun ThemePreview(theme: AppTheme, modifier: Modifier) {
    val light = theme == AppTheme.LIGHT || theme == AppTheme.SYSTEM
    Canvas(modifier) {
        // 跟随系统：左上浅、右下深，沿对角线切开
        if (theme == AppTheme.SYSTEM) {
            drawRect(PreviewLightSurface)
            val split = Path().apply {
                moveTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(split, PreviewDarkSurface)
        } else if (light) {
            drawRect(PreviewLightSurface)
        } else {
            drawRect(PreviewDarkSurface)
        }

        // 两条示意文字，长度不同才像真的文案
        val barHeight = size.height * 0.075f
        val barRadius = CornerRadius(barHeight / 2f)
        val barLeft = size.width * 0.16f
        val barTop = size.height * 0.2f
        listOf(0.46f, 0.32f).forEachIndexed { index, widthRatio ->
            drawRoundRect(
                color = if (light) PreviewLightBar else PreviewDarkBar,
                topLeft = Offset(barLeft, barTop + index * barHeight * 2.4f),
                size = Size(size.width * widthRatio, barHeight),
                cornerRadius = barRadius,
            )
        }

        // 右下角的示意色点：坐在哪一半配色上，就用那一半的强调色
        drawCircle(
            color = if (theme == AppTheme.LIGHT) PreviewLightAccent else PreviewDarkAccent,
            radius = size.minDimension * 0.085f,
            center = Offset(size.width * 0.76f, size.height * 0.73f),
        )

        // 浅色预览是白底白卡，用细边把轮廓拉出来
        drawRoundRect(
            color = if (light) PreviewLightEdge else PreviewDarkEdge,
            cornerRadius = CornerRadius(size.minDimension * 0.06f),
            style = Stroke(width = PreviewEdgeWidth.toPx()),
        )
    }
}

/** 月亮图标：整圆挖掉偏移的一块，剩下的就是一弯月牙；挖掉的颜色取卡片底色。 */
@Composable
private fun MoonGlyph(
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val radius = size.minDimension / 2f
        drawCircle(color = tint, radius = radius, center = center)
        drawCircle(
            color = background,
            radius = radius * 0.84f,
            center = Offset(center.x + radius * 0.42f, center.y - radius * 0.38f),
        )
    }
}

/** 预览色板：浅色/深色两套固定值，和原型的两套配色一致。 */
private val PreviewLightSurface = Color(0xFFFFFFFF)
private val PreviewLightEdge = Color(0xFFE7E8EE)
private val PreviewLightBar = Color(0xFF7A7D8C)
private val PreviewLightAccent = Color(0xFF4F46E5)
private val PreviewDarkSurface = Color(0xFF171925)
private val PreviewDarkEdge = Color(0xFF262938)
private val PreviewDarkBar = Color(0xFF8C90A6)
private val PreviewDarkAccent = Color(0xFFA5B4FC)
private val PreviewAspectRatio = 1.55f
private val PreviewRingWidth = 2.dp
private val PreviewRingGap = 4.dp
private val PreviewEdgeWidth = 1.dp
private val PreviewShape = RoundedCornerShape(12.dp)
private val PreviewRingShape = RoundedCornerShape(16.dp)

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

/**
 * 检查更新：进去先用一句话说明「点了才查」，不自动请求网络。
 *
 * 有新版本时把发布说明摊开，并提供应用内下载与安装；安装包文件由系统安装器接管，
 * 未知来源授权由系统自己弹窗询问。
 */
@Composable
private fun UpdatePage(
    check: UpdateCheckUi,
    install: UpdateInstallUi,
    currentVersion: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (String) -> Unit,
) {
    val context = LocalContext.current
    // 有新版本时的信息在下面几处都要用，提到最前面
    val available = check as? UpdateCheckUi.Available

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsHeader(title = stringResource(R.string.settings_update))
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(CardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_update_current, currentVersion.ifBlank { "—" }),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = when (val state = check) {
                            UpdateCheckUi.Idle -> stringResource(R.string.settings_update_idle)
                            UpdateCheckUi.Checking -> stringResource(R.string.settings_update_checking)
                            UpdateCheckUi.UpToDate -> stringResource(R.string.settings_update_latest)
                            is UpdateCheckUi.Available -> stringResource(
                                R.string.settings_update_available,
                                state.info.latestVersion,
                            )
                            is UpdateCheckUi.Failed -> stringResource(R.string.settings_update_failed)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (check is UpdateCheckUi.Available) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    // 有新版本但没有正文：说明这次是从限流回退的信息流读到的，讲清楚而不是留一片空白
                    if (available != null && available.info.releaseNotes.isBlank()) {
                        Text(
                            text = stringResource(R.string.settings_update_no_notes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (check is UpdateCheckUi.Failed) {
                        Text(
                            text = check.error.toHomeUiText().asString(context),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            val notes = available?.info?.releaseNotes.orEmpty()
            if (notes.isNotBlank()) {
                // 发布说明从 API 或信息流拿到，已剥成纯文本：这里整块原文展示
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(CardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    )
                }
            }

            // 下载进度：只有真的在下载时才出现，旁边配一个能真的停下来的取消按钮
            if (install is UpdateInstallUi.Downloading) {
                Text(
                    text = install.progressText(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val fraction = install.fractionOrNull()
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                TextButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.settings_update_cancel))
                }
            }
            if (install is UpdateInstallUi.Failed) {
                Text(
                    text = install.error.toHomeUiText().asString(context),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            when {
                // 已下好：主按钮变「立即安装」
                install is UpdateInstallUi.Ready -> Button(
                    onClick = { onInstall(install.path) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.settings_update_install))
                }

                // 有新版本且发布带 APK：主按钮是「下载更新」
                available != null && available.info.canInstallInApp -> Button(
                    onClick = onDownload,
                    enabled = install !is UpdateInstallUi.Downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (install is UpdateInstallUi.Downloading) {
                            stringResource(R.string.settings_update_downloading)
                        } else {
                            stringResource(R.string.settings_update_download)
                        },
                    )
                }

                // 没有 APK 或还没查：原来的检查 / 打开发布页
                else -> Button(
                    onClick = {
                        val url = available?.info?.releaseUrl
                        if (url.isNullOrBlank()) onCheck() else context.startActivity(
                            Intent(Intent.ACTION_VIEW, url.toUri()),
                        )
                    },
                    enabled = check !is UpdateCheckUi.Checking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when (check) {
                            UpdateCheckUi.Checking -> stringResource(R.string.settings_update_checking_button)
                            is UpdateCheckUi.Available -> stringResource(R.string.settings_update_open_release)
                            else -> stringResource(R.string.settings_update_check_again)
                        },
                    )
                }
            }

            // 有新版本时保留一个发布页入口，方便看完整说明或手动下载
            if (available != null) {
                TextButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, available.info.releaseUrl.toUri()))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.settings_update_open_release))
                }
            }
        }
    }
}

/** 进度文案：总大小未知时只说已经下了多少。 */
@Composable
private fun UpdateInstallUi.Downloading.progressText(): String {
    val downloadedMb = downloadedBytes / (1024.0 * 1024.0)
    val total = totalBytes
    return if (total != null && total > 0) {
        val percent = (downloadedBytes * 100 / total).coerceIn(0, 100)
        stringResource(R.string.settings_update_progress, percent)
    } else {
        stringResource(R.string.settings_update_progress_unknown, downloadedMb)
    }
}

private fun UpdateInstallUi.Downloading.fractionOrNull(): Float? {
    val total = totalBytes ?: return null
    if (total <= 0) return null
    return (downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
}

/**
 * 关于：应用名、版本、一句说明，以及打开仓库与发布页的入口。
 *
 * 只做展示，没有可改的状态；版本号沿用检查更新页那一份。
 */
@Composable
private fun AboutPage(currentVersion: String) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsHeader(title = stringResource(R.string.settings_about))
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 品牌卡：图标位置用一弯月牙占位，和设置页头部的标记同款
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(CardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.shapes.large,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MoonGlyph(
                            tint = MaterialTheme.colorScheme.primary,
                            background = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_about_app_name),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_about_version,
                            currentVersion.ifBlank { "—" },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_about_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            AboutLinkRow(
                title = stringResource(R.string.settings_about_repository),
                subtitle = REPOSITORY_URL.removePrefix("https://"),
                onClick = { context.openUrl(REPOSITORY_URL) },
            )
            AboutLinkRow(
                title = stringResource(R.string.settings_about_releases),
                subtitle = stringResource(R.string.settings_about_releases_subtitle),
                onClick = { context.openUrl("$REPOSITORY_URL/releases") },
            )
        }
    }
}

/** 关于页里的一条外链：点开交给系统浏览器。 */
@Composable
private fun AboutLinkRow(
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
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 打开外部链接；没有浏览器时不至于把界面搞崩。 */
private fun android.content.Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (error: android.content.ActivityNotFoundException) {
        // 没有能处理这个链接的应用：静默放弃，不要因为点了一条外链崩溃
        android.util.Log.w("SettingsScreen", "no activity for ${error.message}")
    }
}

/** 仓库地址：关于页与技术信息都指这里，换仓库只改这一处。 */
private const val REPOSITORY_URL = "https://github.com/haiyutian25/Jasmine"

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
