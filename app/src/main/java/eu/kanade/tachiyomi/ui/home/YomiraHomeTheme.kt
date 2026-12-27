package eu.kanade.tachiyomi.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * Home-only visual language. The rest of Mihon's surfaces keep the user's selected app theme.
 */
@Composable
internal fun YomiraHomeTheme(content: @Composable () -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = if (isDark) {
        darkColorScheme(
            primary = HomePalette.Dark.sage,
            onPrimary = HomePalette.Dark.onSage,
            primaryContainer = HomePalette.Dark.sageContainer,
            onPrimaryContainer = HomePalette.Dark.onSageContainer,
            secondary = HomePalette.Dark.terracotta,
            onSecondary = HomePalette.Dark.onTerracotta,
            background = HomePalette.Dark.background,
            onBackground = HomePalette.Dark.text,
            surface = HomePalette.Dark.surface,
            onSurface = HomePalette.Dark.text,
            surfaceVariant = HomePalette.Dark.surfaceVariant,
            onSurfaceVariant = HomePalette.Dark.secondaryText,
            outline = HomePalette.Dark.border,
            outlineVariant = HomePalette.Dark.border,
            surfaceContainerLowest = HomePalette.Dark.background,
            surfaceContainerLow = HomePalette.Dark.surface,
            surfaceContainer = HomePalette.Dark.surfaceVariant,
            surfaceContainerHigh = HomePalette.Dark.elevated,
            surfaceContainerHighest = HomePalette.Dark.elevated,
        )
    } else {
        lightColorScheme(
            primary = HomePalette.Light.sage,
            onPrimary = HomePalette.Light.onSage,
            primaryContainer = HomePalette.Light.sageContainer,
            onPrimaryContainer = HomePalette.Light.onSageContainer,
            secondary = HomePalette.Light.terracotta,
            onSecondary = HomePalette.Light.onTerracotta,
            background = HomePalette.Light.background,
            onBackground = HomePalette.Light.text,
            surface = HomePalette.Light.surface,
            onSurface = HomePalette.Light.text,
            surfaceVariant = HomePalette.Light.surfaceVariant,
            onSurfaceVariant = HomePalette.Light.secondaryText,
            outline = HomePalette.Light.border,
            outlineVariant = HomePalette.Light.border,
            surfaceContainerLowest = HomePalette.Light.background,
            surfaceContainerLow = HomePalette.Light.surface,
            surfaceContainer = HomePalette.Light.surfaceVariant,
            surfaceContainerHigh = HomePalette.Light.elevated,
            surfaceContainerHighest = HomePalette.Light.elevated,
        )
    }

    val typography = MaterialTheme.typography.copy(
        displaySmall = MaterialTheme.typography.displaySmall.copy(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Normal,
        ),
        headlineMedium = MaterialTheme.typography.headlineMedium.copy(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Normal,
        ),
        titleLarge = MaterialTheme.typography.titleLarge.copy(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
        ),
    )

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        content = content,
    )
}

private object HomePalette {
    object Light {
        val background = androidx.compose.ui.graphics.Color(0xFFF5F1E9)
        val surface = androidx.compose.ui.graphics.Color(0xFFFFFCF6)
        val elevated = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
        val surfaceVariant = androidx.compose.ui.graphics.Color(0xFFF0EADF)
        val text = androidx.compose.ui.graphics.Color(0xFF39342D)
        val secondaryText = androidx.compose.ui.graphics.Color(0xFF756C61)
        val border = androidx.compose.ui.graphics.Color(0xFFE7DED1)
        val sage = androidx.compose.ui.graphics.Color(0xFF7D8971)
        val onSage = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
        val sageContainer = androidx.compose.ui.graphics.Color(0xFFE5E9DE)
        val onSageContainer = androidx.compose.ui.graphics.Color(0xFF3E4937)
        val terracotta = androidx.compose.ui.graphics.Color(0xFFA96650)
        val onTerracotta = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
    }

    object Dark {
        val background = androidx.compose.ui.graphics.Color(0xFF201F1B)
        val surface = androidx.compose.ui.graphics.Color(0xFF292721)
        val elevated = androidx.compose.ui.graphics.Color(0xFF333027)
        val surfaceVariant = androidx.compose.ui.graphics.Color(0xFF302D25)
        val text = androidx.compose.ui.graphics.Color(0xFFF1E9DC)
        val secondaryText = androidx.compose.ui.graphics.Color(0xFFB9AD9D)
        val border = androidx.compose.ui.graphics.Color(0xFF454035)
        val sage = androidx.compose.ui.graphics.Color(0xFFA9B49A)
        val onSage = androidx.compose.ui.graphics.Color(0xFF262D23)
        val sageContainer = androidx.compose.ui.graphics.Color(0xFF3E4937)
        val onSageContainer = androidx.compose.ui.graphics.Color(0xFFE2E9D9)
        val terracotta = androidx.compose.ui.graphics.Color(0xFFD39A80)
        val onTerracotta = androidx.compose.ui.graphics.Color(0xFF382117)
    }
}
