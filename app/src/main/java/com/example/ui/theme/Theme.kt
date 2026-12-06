package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.example.domain.model.ThemeMode

private val CashmereLightColorScheme = lightColorScheme(
    primary = EspressoDark,          // #3A2E2B
    onPrimary = IvoryCream,          // #F1E9E2
    primaryContainer = SoftOat,      // #D5C7B0
    onPrimaryContainer = EspressoDark,
    secondary = WarmUmber,           // #8A6D5A
    onSecondary = IvoryCream,
    secondaryContainer = BlushSilk,  // #E5D8D0
    onSecondaryContainer = EspressoDark,
    tertiary = CashmereSand,         // #BDA890
    onTertiary = EspressoDark,
    tertiaryContainer = SoftOat,     // #D5C7B0
    onTertiaryContainer = EspressoDark,
    background = IvoryCream,         // #F1E9E2
    onBackground = EspressoDark,     // #3A2E2B
    surface = BlushSilk,             // #E5D8D0
    onSurface = EspressoDark,        // #3A2E2B
    surfaceVariant = SoftOat,        // #D5C7B0
    onSurfaceVariant = WarmUmber,    // #8A6D5A
    outline = CashmereSand,          // #BDA890
    outlineVariant = SoftOat         // #D5C7B0
)

private val CashmereDarkColorScheme = darkColorScheme(
    primary = SoftOat,               // #D5C7B0
    onPrimary = DeepCocoaBg,
    primaryContainer = EspressoDark, // #3A2E2B
    onPrimaryContainer = IvoryCream,
    secondary = CashmereSand,        // #BDA890
    onSecondary = DeepCocoaBg,
    secondaryContainer = EspressoDark,
    onSecondaryContainer = BlushSilk,
    tertiary = WarmUmber,            // #8A6D5A
    onTertiary = IvoryCream,
    tertiaryContainer = EspressoDark,
    onTertiaryContainer = SoftOat,
    background = DeepCocoaBg,
    onBackground = IvoryCream,       // #F1E9E2
    surface = DeepCocoaSurface,
    onSurface = IvoryCream,
    surfaceVariant = DeepCocoaVariant, // #3A2E2B
    onSurfaceVariant = CashmereSand, // #BDA890
    outline = WarmUmber,             // #8A6D5A
    outlineVariant = EspressoDark
)

@Composable
fun MyApplicationTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) {
        CashmereDarkColorScheme
    } else {
        CashmereLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
