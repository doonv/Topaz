package doonv.topaz.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

val LocalHighlightedFontFamily = compositionLocalOf {
    GoogleSansHighlighted
}

@Composable
fun TopazTheme(
    useSystemFont: Boolean,
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> TopazDarkColorScheme
        else -> TopazLightColorScheme
    }
    val typography = remember(useSystemFont) {
        if (useSystemFont) Typography else Typography.withFamily(GoogleSans)
    }

    val highlightedFont = if (useSystemFont) {
        FontFamily.Default
    } else {
        GoogleSansHighlighted
    }

    CompositionLocalProvider(
        LocalHighlightedFontFamily provides highlightedFont,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
