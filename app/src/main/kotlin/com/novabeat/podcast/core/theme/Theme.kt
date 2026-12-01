package com.novabeat.podcast.core.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkScheme = darkColorScheme(
    primary = BrandGreen,
    onPrimary = OnBrandInk,
    primaryContainer = BrandGreenDeep,
    onPrimaryContainer = PureWhite,
    background = SurfaceInk,
    onBackground = PureWhite,
    surface = SurfaceInk,
    onSurface = PureWhite,
    surfaceVariant = ContainerCharcoal,
    onSurfaceVariant = SecondaryGrey,
    outline = OutlineDark,
    error = ErrorRed,
    onError = SurfaceInk,
)

private val LightScheme = lightColorScheme(
    primary = BrandGreenDeep,
    onPrimary = PureWhite,
    primaryContainer = BrandGreen,
    onPrimaryContainer = SurfaceInk,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = ContainerLight,
    onSurfaceVariant = SecondaryLight,
    outline = SecondaryLight,
    error = ErrorRed,
    onError = PureWhite,
)

val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    }
}

/**
 * 主题切换对全部主要语义角色做颜色插值，不闪白。
 * 系统开启「减弱动态效果」时由 LocalReducedMotion 通知屏幕退化为即时状态切换。
 */
@Composable
fun NovaBeatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val target = if (darkTheme) DarkScheme else LightScheme
    val spec = tween<Color>(NovaBeatMotion.ThemeFade)

    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val background by animateColorAsState(target.background, spec, label = "background")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "onBackground")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant")

    val scheme = target.copy(
        primary = primary,
        onPrimary = onPrimary,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
    )

    MaterialTheme(
        colorScheme = scheme,
        typography = NovaBeatTypography,
        shapes = NovaBeatShapes,
    ) {
        CompositionLocalProvider(LocalReducedMotion provides rememberReducedMotion()) {
            content()
        }
    }
}
