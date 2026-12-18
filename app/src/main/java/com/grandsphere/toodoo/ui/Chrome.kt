package com.grandsphere.toodoo.ui

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.grandsphere.toodoo.R

private val SymbolFamily = FontFamily(
    Font(
        R.font.material_symbols_outlined,
        weight = FontWeight.W300,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(300),
            FontVariation.Setting("FILL", 0f),
            FontVariation.Setting("GRAD", 0f),
            FontVariation.Setting("opsz", 24f),
        ),
    ),
)

fun symbolLiga(name: String): String = when (name) {
    "expand_less" -> "keyboard_arrow_up"
    "expand_more" -> "keyboard_arrow_down"
    else -> name
}

@Composable
fun SymbolIcon(
    name: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    val described = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else {
        modifier
    }
    Box(described.size(size), contentAlignment = Alignment.Center) {
        Text(
            text = symbolLiga(name),
            color = tint,
            fontSize = with(LocalDensity.current) { size.toSp() * 0.92f },
            fontFamily = SymbolFamily,
            fontWeight = FontWeight.W300,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            lineHeight = size.value.sp,
            style = TextStyle(fontFeatureSettings = "liga, rlig"),
        )
    }
}

fun Window.applyToodooImmersive(bgArgb: Int) {
    WindowCompat.setDecorFitsSystemWindows(this, false)
    addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
    clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
    statusBarColor = bgArgb
    navigationBarColor = bgArgb
    setBackgroundDrawable(ColorDrawable(bgArgb))
    if (Build.VERSION.SDK_INT >= 28) {
        attributes = attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
    if (Build.VERSION.SDK_INT >= 29) {
        isStatusBarContrastEnforced = false
        isNavigationBarContrastEnforced = false
    }
    hideToodooSystemBars()
}

fun Window.hideToodooSystemBars() {
    val shown = ViewCompat.getRootWindowInsets(decorView)
        ?.isVisible(WindowInsetsCompat.Type.systemBars()) ?: true
    if (!shown) return
    val controller = WindowCompat.getInsetsController(this, decorView)
    controller.hide(WindowInsetsCompat.Type.systemBars())
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
}

@Composable
fun ToodooScreenBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onTitleClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val on = MaterialTheme.colorScheme.onBackground
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            SymbolIcon("arrow_back", contentDescription = "Back", tint = on)
        }
        Text(
            title,
            color = on,
            fontSize = 16.sp,
            modifier = Modifier
                .weight(1f)
                .then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        CompositionLocalProvider(LocalContentColor provides on) {
            actions()
        }
    }
}

@Composable
fun ToodooAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val glow = scheme.onBackground
    val scaledDensity = LocalDensity.current
    val shape = RoundedCornerShape(12.dp)
    BasicAlertDialog(onDismissRequest = onDismissRequest) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            MaterialTheme(colorScheme = scheme) {
            Box(
                Modifier
                    .padding(8.dp)
                    .drawBehind {
                        val extra = 1.5.dp.toPx()
                        drawRoundRect(
                            color = glow.copy(alpha = 0.005f),
                            topLeft = Offset(-extra, -extra),
                            size = Size(size.width + extra * 2f, size.height + extra * 2f),
                            cornerRadius = CornerRadius(12.dp.toPx() + extra * 0.3f),
                        )
                    }
                    .shadow(6.dp, shape, clip = false, ambientColor = glow.copy(alpha = 0.03f), spotColor = glow.copy(alpha = 0.018f))
                    .clip(shape)
                    .background(scheme.background),
            ) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 10.dp)) {
                    if (title != null) {
                        CompositionLocalProvider(LocalContentColor provides glow) {
                            ProvideTextStyle(TextStyle(fontSize = 16.sp, color = glow), title)
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (text != null) {
                        CompositionLocalProvider(LocalContentColor provides glow) {
                            ProvideTextStyle(TextStyle(fontSize = 16.sp, color = glow.copy(alpha = 0.7f)), text)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
            }
        }
    }
}

@Composable
fun CollapsibleSection(
    title: String,
    hint: String,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }
    val bg = MaterialTheme.colorScheme.background
    val tint = MaterialTheme.colorScheme.surfaceVariant
    val fill = Color(
        red = tint.red * 0.4f + bg.red * 0.6f,
        green = tint.green * 0.4f + bg.green * 0.6f,
        blue = tint.blue * 0.4f + bg.blue * 0.6f,
        alpha = 1f,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = fill,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .semantics {
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                        customActions = listOf(
                            CustomAccessibilityAction("Hint") {
                                showHint = true
                                true
                            },
                        )
                    }
                    .combinedClickable(
                        onClick = { expanded = !expanded },
                        onLongClick = { showHint = true },
                    )
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                SymbolIcon(
                    if (expanded) "expand_less" else "expand_more",
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (expanded) {
                Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    content()
                }
            }
        }
    }
    if (showHint) {
        ToodooAlertDialog(
            onDismissRequest = { showHint = false },
            title = { Text(title) },
            text = { Text(hint) },
            confirmButton = { TextButton(onClick = { showHint = false }) { Text("OK") } },
        )
    }
}

@Composable
fun ColourSettingRow(
    label: String,
    argb: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(argb))
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        )
        Text(
            label,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            fontSize = 16.sp,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
fun SettingsSwitchRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
fun SettingsTapRow(
    label: String,
    onClick: () -> Unit,
    onShare: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            fontSize = 16.sp,
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
        )
        if (onShare != null) {
            IconButton(onClick = onShare) {
                SymbolIcon("share", contentDescription = "Share", tint = MaterialTheme.colorScheme.onBackground, size = 20.dp)
            }
        }
    }
}

@Composable
fun ToodooDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        containerColor = scheme.background,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        val menu = this
        CompositionLocalProvider(LocalDensity provides density) {
            MaterialTheme(colorScheme = scheme) {
                with(menu) { content() }
            }
        }
    }
}

@Composable
fun ToodooOverlay(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
                }
            },
        content = content,
    )
}
