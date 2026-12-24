package io.github.wahaya1122.xiaoaiopenai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahaya1122.xiaoaiopenai.domain.UiStyle
import io.github.wahaya1122.xiaoaiopenai.ui.theme.LocalIsDarkTheme
import io.github.wahaya1122.xiaoaiopenai.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar as MiuixFloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem as MiuixFloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle as MiuixSmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.preference.ArrowPreference as MiuixArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference as MiuixSwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog as MiuixWindowDialog

data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun isMiuixStyle(): Boolean = LocalUiStyle.current == UiStyle.MIUIX

@Composable
fun primaryTextColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.onSurface
} else {
    MaterialTheme.colorScheme.onSurface
}

@Composable
fun secondaryTextColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.onSurfaceVariantSummary
} else {
    MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun accentColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.primary
} else {
    MaterialTheme.colorScheme.primary
}

@Composable
fun accentContainerColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.primaryContainer
} else {
    MaterialTheme.colorScheme.primaryContainer
}

@Composable
fun onAccentContainerColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.onPrimaryContainer
} else {
    MaterialTheme.colorScheme.onPrimaryContainer
}

@Composable
fun subtleContainerColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.surfaceContainerHigh
} else {
    MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun successColor(): Color = if (LocalIsDarkTheme.current) Color(0xFF6DD58C) else Color(0xFF146C2E)

@Composable
fun warningColor(): Color = if (LocalIsDarkTheme.current) Color(0xFFF6C15A) else Color(0xFFB45309)

@Composable
fun errorColor(): Color = if (isMiuixStyle()) {
    MiuixTheme.colorScheme.error
} else {
    MaterialTheme.colorScheme.error
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScaffold(
    title: String,
    subtitle: String? = null,
    tabs: List<NavTabItem>,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    miuixFloatingNavBar: Boolean = false,
    miuixLiquidGlass: Boolean = false,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues, NestedScrollConnection?) -> Unit
) {
    if (isMiuixStyle()) {
        val scrollBehavior = MiuixScrollBehavior()
        val surfaceColor = MiuixTheme.colorScheme.surface
        val shaderSupported = isRuntimeShaderSupported()
        val backdrop: LayerBackdrop? = if (miuixLiquidGlass && shaderSupported) {
            rememberLayerBackdrop {
                drawRect(surfaceColor)
                drawContent()
            }
        } else {
            null
        }
        val blurActive = miuixLiquidGlass && backdrop != null
        val isDark = LocalIsDarkTheme.current

        MiuixScaffold(
            containerColor = surfaceColor,
            topBar = {
                if (miuixLiquidGlass) {
                    if (blurActive) {
                        Box(
                            modifier = Modifier.textureBlur(
                                backdrop = backdrop,
                                shape = RectangleShape,
                                blurRadius = 25f,
                                colors = BlurDefaults.blurColors(
                                    blendColors = listOf(
                                        BlendColorEntry(color = surfaceColor.copy(alpha = 0.72f))
                                    )
                                )
                            )
                        ) {
                            MiuixTopAppBar(
                                title = title,
                                subtitle = subtitle.orEmpty(),
                                color = Color.Transparent,
                                scrollBehavior = scrollBehavior
                            )
                        }
                    } else {
                        MiuixTopAppBar(
                            title = title,
                            subtitle = subtitle.orEmpty(),
                            color = surfaceColor.copy(alpha = 0.86f),
                            scrollBehavior = scrollBehavior
                        )
                    }
                } else {
                    MiuixTopAppBar(
                        title = title,
                        subtitle = subtitle.orEmpty(),
                        scrollBehavior = scrollBehavior
                    )
                }
            },
            bottomBar = {
                when {
                    miuixFloatingNavBar && miuixLiquidGlass -> {
                        LiquidGlassFloatingNavigationBar(
                            items = tabs,
                            selectedIndex = selectedTab,
                            onItemClick = onSelectTab,
                            backdrop = backdrop,
                            isBlurActive = blurActive
                        )
                    }
                    miuixFloatingNavBar -> {
                        MiuixFloatingNavigationBar(
                            color = MiuixTheme.colorScheme.surfaceContainer,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            shadowElevation = 4.dp
                        ) {
                            tabs.forEachIndexed { index, item ->
                                val selected = selectedTab == index
                                MiuixFloatingNavigationBarItem(
                                    selected = selected,
                                    onClick = { onSelectTab(index) },
                                    icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                    label = item.label
                                )
                            }
                        }
                    }
                    miuixLiquidGlass -> {
                        if (blurActive) {
                            Box(
                                modifier = Modifier.textureBlur(
                                    backdrop = backdrop,
                                    shape = RectangleShape,
                                    blurRadius = 25f,
                                    colors = BlurDefaults.blurColors(
                                        blendColors = listOf(
                                            BlendColorEntry(color = surfaceColor.copy(alpha = 0.72f))
                                        )
                                    )
                                )
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(Color.White.copy(alpha = if (isDark) 0.14f else 0.55f))
                                    )
                                    MiuixNavigationBar(
                                        color = Color.Transparent,
                                        showDivider = false
                                    ) {
                                        tabs.forEachIndexed { index, item ->
                                            val selected = selectedTab == index
                                            MiuixNavigationBarItem(
                                                selected = selected,
                                                onClick = { onSelectTab(index) },
                                                icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                                label = item.label
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            MiuixNavigationBar(
                                color = surfaceColor.copy(alpha = 0.86f),
                                showDivider = true
                            ) {
                                tabs.forEachIndexed { index, item ->
                                    val selected = selectedTab == index
                                    MiuixNavigationBarItem(
                                        selected = selected,
                                        onClick = { onSelectTab(index) },
                                        icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                        label = item.label
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        MiuixNavigationBar(
                            color = surfaceColor,
                            showDivider = true
                        ) {
                            tabs.forEachIndexed { index, item ->
                                val selected = selectedTab == index
                                MiuixNavigationBarItem(
                                    selected = selected,
                                    onClick = { onSelectTab(index) },
                                    icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                    label = item.label
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = floatingActionButton
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
            ) {
                content(innerPadding, scrollBehavior.nestedScrollConnection)
            }
        }
    } else {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(title, fontWeight = FontWeight.SemiBold)
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                NavigationBar {
                    tabs.forEachIndexed { index, item ->
                        val selected = selectedTab == index
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelectTab(index) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                    }
                }
            },
            floatingActionButton = floatingActionButton
        ) { innerPadding ->
            content(innerPadding, null)
        }
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    insidePadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    if (isMiuixStyle()) {
        val bg = containerColor ?: MiuixTheme.colorScheme.surfaceContainer
        MiuixCard(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            colors = MiuixCardDefaults.defaultColors(
                color = bg,
                contentColor = MiuixTheme.colorScheme.onSurfaceContainer
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(insidePadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    } else {
        ElevatedCard(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = containerColor ?: MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(insidePadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
fun PreferenceGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    if (isMiuixStyle()) {
        MiuixCard(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            colors = MiuixCardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer,
                contentColor = MiuixTheme.colorScheme.onSurfaceContainer
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    } else {
        ElevatedCard(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                content = content
            )
        }
    }
}

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: Int = 14,
    fontWeight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE
) {
    val resolvedColor = if (color == Color.Unspecified) primaryTextColor() else color
    if (isMiuixStyle()) {
        MiuixText(
            text = text,
            modifier = modifier,
            color = resolvedColor,
            fontSize = fontSize.sp,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    } else {
        Text(
            text = text,
            modifier = modifier,
            color = resolvedColor,
            fontSize = fontSize.sp,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AppDivider(modifier: Modifier = Modifier) {
    if (isMiuixStyle()) {
        MiuixHorizontalDivider(
            modifier = modifier,
            color = MiuixTheme.colorScheme.dividerLine
        )
    } else {
        HorizontalDivider(modifier = modifier)
    }
}

@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (isMiuixStyle()) {
        MiuixCheckbox(
            state = ToggleableState(checked),
            onClick = { onCheckedChange(!checked) },
            modifier = modifier,
            enabled = enabled
        )
    } else {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (isMiuixStyle()) {
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            cornerRadius = 14.dp,
            colors = MiuixButtonDefaults.textButtonColorsPrimary(),
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        )
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (isMiuixStyle()) {
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            cornerRadius = 14.dp,
            colors = MiuixButtonDefaults.textButtonColors(),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        )
    } else {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun OutlinedActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (isMiuixStyle()) {
        val borderColor = if (enabled) {
            MiuixTheme.colorScheme.outline
        } else {
            MiuixTheme.colorScheme.outline.copy(alpha = 0.4f)
        }
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier.border(1.dp, borderColor, RoundedCornerShape(14.dp)),
            enabled = enabled,
            cornerRadius = 14.dp,
            colors = MiuixButtonDefaults.textButtonColors(
                color = Color.Transparent,
                textColor = MiuixTheme.colorScheme.onSurface
            ),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingContent: (@Composable () -> Unit)? = null
) {
    if (isMiuixStyle()) {
        MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            useLabelAsPlaceholder = true,
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 14.dp,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            trailingIcon = trailingContent
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            shape = RoundedCornerShape(14.dp),
            modifier = modifier.fillMaxWidth(),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            trailingIcon = trailingContent
        )
    }
}

@Composable
fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) accentContainerColor() else subtleContainerColor()
    val fg = if (selected) onAccentContainerColor() else secondaryTextColor()
    val shape = RoundedCornerShape(if (isMiuixStyle()) 12.dp else 10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) accentColor().copy(alpha = 0.45f) else Color.Transparent,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        AppText(
            text = label,
            fontSize = 12,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun StatusBadge(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        AppText(
            text = text,
            fontSize = 11,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (isMiuixStyle()) {
                    MiuixTheme.colorScheme.surface.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                }
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AppText(
            text = value,
            fontSize = 16,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
        AppText(
            text = label,
            fontSize = 11,
            color = secondaryTextColor(),
            maxLines = 1
        )
    }
}

@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String = "关闭",
    content: @Composable ColumnScope.() -> Unit
) {
    if (isMiuixStyle()) {
        MiuixWindowDialog(
            show = true,
            title = title,
            onDismissRequest = onDismiss
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiuixTextButton(
                        text = dismissText,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        cornerRadius = 14.dp,
                        colors = MiuixButtonDefaults.textButtonColors()
                    )
                    if (confirmText != null && onConfirm != null) {
                        MiuixTextButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f),
                            cornerRadius = 14.dp,
                            colors = MiuixButtonDefaults.textButtonColorsPrimary()
                        )
                    }
                }
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            title = { Text(title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
            },
            confirmButton = {
                if (confirmText != null && onConfirm != null) {
                    TextButton(onClick = onConfirm) {
                        Text(confirmText)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(dismissText)
                }
            }
        )
    }
}

@Composable
fun SwitchSettingRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    inPreferenceGroup: Boolean = false
) {
    if (isMiuixStyle()) {
        MiuixSwitchPreference(
            checked = checked,
            onCheckedChange = onCheckedChange,
            title = title,
            summary = subtitle,
            enabled = enabled,
            insideMargin = if (inPreferenceGroup) {
                PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            } else {
                PaddingValues(horizontal = 0.dp, vertical = 4.dp)
            }
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                AppText(title, fontSize = 15, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    AppText(subtitle, fontSize = 12, color = secondaryTextColor())
                }
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
fun ClickableSettingRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailingText: String? = null,
    inPreferenceGroup: Boolean = false,
    onClick: () -> Unit
) {
    if (isMiuixStyle()) {
        MiuixArrowPreference(
            title = title,
            summary = subtitle,
            onClick = onClick,
            insideMargin = if (inPreferenceGroup) {
                PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            } else {
                PaddingValues(horizontal = 0.dp, vertical = 6.dp)
            },
            startAction = icon?.let { ic ->
                {
                    Icon(
                        imageVector = ic,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(20.dp)
                    )
                }
            },
            endActions = {
                if (!trailingText.isNullOrBlank()) {
                    AppText(
                        text = trailingText,
                        fontSize = 13,
                        color = secondaryTextColor(),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                AppText(title, fontSize = 15, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    AppText(subtitle, fontSize = 12, color = secondaryTextColor())
                }
            }
            if (!trailingText.isNullOrBlank()) {
                AppText(
                    trailingText,
                    fontSize = 13,
                    color = accentColor(),
                    fontWeight = FontWeight.Medium
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = secondaryTextColor(),
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(18.dp)
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, topPadding: Dp = 4.dp) {
    if (isMiuixStyle()) {
        MiuixSmallTitle(
            text = title,
            modifier = Modifier.padding(top = topPadding),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        )
    } else {
        AppText(
            text = title,
            modifier = Modifier.padding(start = 6.dp, top = topPadding, bottom = 2.dp),
            fontSize = 13,
            fontWeight = FontWeight.SemiBold,
            color = accentColor()
        )
    }
}
