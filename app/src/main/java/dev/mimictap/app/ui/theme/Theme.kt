package dev.mimictap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MimicTapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    glassStyle: GlassStyle = GlassStyle.LIQUID,
    glassBlur: Int = GLASS_BLUR_DEFAULT,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (darkTheme) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }

    CompositionLocalProvider(
        LocalGlassStyle provides glassStyle,
        LocalGlassBlur provides glassBlur.toFloat().toGlassBlur(),
        LocalIsDarkTheme provides darkTheme,
    ) {
        MaterialExpressiveTheme(
            motionScheme = MotionScheme.expressive(),
            colorScheme = colorScheme,
            content = content,
        )
    }
}
