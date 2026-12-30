package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("Auto"),
    LIGHT("Clair"),
    DARK("Sombre");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class ColorPalette(
    val label: String,
    val subtitle: String,
    val swatchPrimary: Color,
    val swatchSecondary: Color,
    val swatchTertiary: Color,
) {
    CORAIL(
        label = "Corail Cinéma",
        subtitle = "Chaleureux & vif",
        swatchPrimary = Color(0xFFFF4D6D),
        swatchSecondary = Color(0xFF7B61FF),
        swatchTertiary = Color(0xFFFFB703),
    ),
    AMETHYSTE(
        label = "Améthyste Néon",
        subtitle = "Studio nocturne",
        swatchPrimary = Color(0xFF8B5CF6),
        swatchSecondary = Color(0xFF22D3EE),
        swatchTertiary = Color(0xFFF472B6),
    ),
    OCEAN(
        label = "Océan Électrique",
        subtitle = "Frais & limpide",
        swatchPrimary = Color(0xFF0EA5E9),
        swatchSecondary = Color(0xFF14B8A6),
        swatchTertiary = Color(0xFFFB7185),
    ),
    EMERAUDE(
        label = "Émeraude Forêt",
        subtitle = "Organique & zen",
        swatchPrimary = Color(0xFF10B981),
        swatchSecondary = Color(0xFF3B82F6),
        swatchTertiary = Color(0xFFF59E0B),
    ),
    AMBRE(
        label = "Ambre Sunset",
        subtitle = "Doré & solaire",
        swatchPrimary = Color(0xFFF59E0B),
        swatchSecondary = Color(0xFFEC4899),
        swatchTertiary = Color(0xFF38BDF8),
    ),
    MONO(
        label = "Mono Éditorial",
        subtitle = "Minimal & précis",
        swatchPrimary = Color(0xFFE63946),
        swatchSecondary = Color(0xFF64748B),
        swatchTertiary = Color(0xFF457B9D),
    );

    companion object {
        fun fromRaw(raw: String?): ColorPalette =
            entries.firstOrNull { it.name == raw } ?: CORAIL
    }
}

enum class VideoViewMode(val label: String) {
    CARDS("Cartes"),
    COMPACT("Compact"),
    GRID("Grille");

    companion object {
        fun fromRaw(raw: String?): VideoViewMode =
            entries.firstOrNull { it.name == raw } ?: CARDS
    }
}

fun buildColorScheme(palette: ColorPalette, darkTheme: Boolean): ColorScheme = when (palette) {
    ColorPalette.CORAIL -> if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFFFF6B86),
            onPrimary = Color(0xFF3A0014),
            primaryContainer = Color(0xFF660F2A),
            onPrimaryContainer = Color(0xFFFFD9DF),
            secondary = Color(0xFF9F8CFF),
            onSecondary = Color(0xFF1D0D5C),
            secondaryContainer = Color(0xFF33237B),
            onSecondaryContainer = Color(0xFFE5DEFF),
            tertiary = Color(0xFFFFC845),
            onTertiary = Color(0xFF3D2A00),
            tertiaryContainer = Color(0xFF5A3F00),
            onTertiaryContainer = Color(0xFFFFE5A3),
            background = Color(0xFF110D1B),
            onBackground = Color(0xFFF4EFF9),
            surface = Color(0xFF171224),
            onSurface = Color(0xFFF4EFF9),
            surfaceVariant = Color(0xFF28203B),
            onSurfaceVariant = Color(0xFFC5BBD8),
            surfaceContainerLowest = Color(0xFF0C0914),
            surfaceContainerLow = Color(0xFF1A1428),
            surfaceContainer = Color(0xFF201930),
            surfaceContainerHigh = Color(0xFF2A213D),
            surfaceContainerHighest = Color(0xFF362B4D),
            outline = Color(0xFF5A4E73),
            outlineVariant = Color(0xFF342B47),
            error = Color(0xFFFF6E6E),
            onError = Color(0xFF420000),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFD9264B),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFD9E1),
            onPrimaryContainer = Color(0xFF3F0013),
            secondary = Color(0xFF5B42D6),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE7E1FF),
            onSecondaryContainer = Color(0xFF1A0062),
            tertiary = Color(0xFFB57200),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFE2AE),
            onTertiaryContainer = Color(0xFF331D00),
            background = Color(0xFFFCF7F8),
            onBackground = Color(0xFF1D1623),
            surface = Color(0xFFFFFBFC),
            onSurface = Color(0xFF1D1623),
            surfaceVariant = Color(0xFFF2E6EA),
            onSurfaceVariant = Color(0xFF594954),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF9F1F4),
            surfaceContainer = Color(0xFFF4EAEF),
            surfaceContainerHigh = Color(0xFFEEE0E6),
            surfaceContainerHighest = Color(0xFFE6D5DD),
            outline = Color(0xFF8C7784),
            outlineVariant = Color(0xFFDFCFD6),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
        )
    }

    ColorPalette.AMETHYSTE -> if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFFA78BFA),
            onPrimary = Color(0xFF230A61),
            primaryContainer = Color(0xFF3D228A),
            onPrimaryContainer = Color(0xFFE9E2FF),
            secondary = Color(0xFF38E4F2),
            onSecondary = Color(0xFF00363B),
            secondaryContainer = Color(0xFF005158),
            onSecondaryContainer = Color(0xFFACF5FC),
            tertiary = Color(0xFFF687BE),
            onTertiary = Color(0xFF4D0A2E),
            tertiaryContainer = Color(0xFF6E1E48),
            onTertiaryContainer = Color(0xFFFFD8EA),
            background = Color(0xFF0C0A18),
            onBackground = Color(0xFFEEEAF9),
            surface = Color(0xFF131024),
            onSurface = Color(0xFFEEEAF9),
            surfaceVariant = Color(0xFF241E3E),
            onSurfaceVariant = Color(0xFFBCB4D6),
            surfaceContainerLowest = Color(0xFF080612),
            surfaceContainerLow = Color(0xFF151228),
            surfaceContainer = Color(0xFF1C1733),
            surfaceContainerHigh = Color(0xFF262042),
            surfaceContainerHighest = Color(0xFF312A54),
            outline = Color(0xFF564D78),
            outlineVariant = Color(0xFF2E274B),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF6435E0),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE9E0FF),
            onPrimaryContainer = Color(0xFF20005E),
            secondary = Color(0xFF006972),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFB3F2FA),
            onSecondaryContainer = Color(0xFF002024),
            tertiary = Color(0xFFAD2768),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFD9E7),
            onTertiaryContainer = Color(0xFF3C0020),
            background = Color(0xFFF8F6FD),
            onBackground = Color(0xFF1A152B),
            surface = Color(0xFFFDFBFF),
            onSurface = Color(0xFF1A152B),
            surfaceVariant = Color(0xFFECE7F7),
            onSurfaceVariant = Color(0xFF4F4668),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF3EFFB),
            surfaceContainer = Color(0xFFEDE8F7),
            surfaceContainerHigh = Color(0xFFE5DEF2),
            surfaceContainerHighest = Color(0xFFDCD3EB),
            outline = Color(0xFF7D7496),
            outlineVariant = Color(0xFFD3CAE4),
        )
    }

    ColorPalette.OCEAN -> if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color(0xFF002F47),
            primaryContainer = Color(0xFF004D70),
            onPrimaryContainer = Color(0xFFC9ECFF),
            secondary = Color(0xFF2DD4BF),
            onSecondary = Color(0xFF003730),
            secondaryContainer = Color(0xFF005248),
            onSecondaryContainer = Color(0xFF9BF5E8),
            tertiary = Color(0xFFFD7C94),
            onTertiary = Color(0xFF4A0019),
            tertiaryContainer = Color(0xFF6D112E),
            onTertiaryContainer = Color(0xFFFFD8E0),
            background = Color(0xFF08121B),
            onBackground = Color(0xFFE7F2F9),
            surface = Color(0xFF0D1A26),
            onSurface = Color(0xFFE7F2F9),
            surfaceVariant = Color(0xFF1B2D3E),
            onSurfaceVariant = Color(0xFFACC2D4),
            surfaceContainerLowest = Color(0xFF050C14),
            surfaceContainerLow = Color(0xFF10202E),
            surfaceContainer = Color(0xFF152736),
            surfaceContainerHigh = Color(0xFF1D3244),
            surfaceContainerHighest = Color(0xFF263E54),
            outline = Color(0xFF47637A),
            outlineVariant = Color(0xFF23384A),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0277B5),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFCDEEFF),
            onPrimaryContainer = Color(0xFF001E30),
            secondary = Color(0xFF006D61),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFA7F3E7),
            onSecondaryContainer = Color(0xFF00201C),
            tertiary = Color(0xFFC02A4F),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFD9DF),
            onTertiaryContainer = Color(0xFF3E0014),
            background = Color(0xFFF3F9FC),
            onBackground = Color(0xFF10212D),
            surface = Color(0xFFFAFDFE),
            onSurface = Color(0xFF10212D),
            surfaceVariant = Color(0xFFE1EEF5),
            onSurfaceVariant = Color(0xFF405768),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFECF4F9),
            surfaceContainer = Color(0xFFE5EFF5),
            surfaceContainerHigh = Color(0xFFDBE8F0),
            surfaceContainerHighest = Color(0xFFD0DFE9),
            outline = Color(0xFF6B8597),
            outlineVariant = Color(0xFFC4D7E3),
        )
    }

    ColorPalette.EMERAUDE -> if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFF34D399),
            onPrimary = Color(0xFF003824),
            primaryContainer = Color(0xFF00573B),
            onPrimaryContainer = Color(0xFFA7F3D0),
            secondary = Color(0xFF60A5FA),
            onSecondary = Color(0xFF002C61),
            secondaryContainer = Color(0xFF0B448A),
            onSecondaryContainer = Color(0xFFD0E4FF),
            tertiary = Color(0xFFFBBF24),
            onTertiary = Color(0xFF3D2700),
            tertiaryContainer = Color(0xFF5D3F00),
            onTertiaryContainer = Color(0xFFFFE49E),
            background = Color(0xFF091310),
            onBackground = Color(0xFFE6F3EE),
            surface = Color(0xFF0E1B17),
            onSurface = Color(0xFFE6F3EE),
            surfaceVariant = Color(0xFF1C2E28),
            onSurfaceVariant = Color(0xFFABC4BB),
            surfaceContainerLowest = Color(0xFF060D0B),
            surfaceContainerLow = Color(0xFF11211C),
            surfaceContainer = Color(0xFF162822),
            surfaceContainerHigh = Color(0xFF1F342D),
            surfaceContainerHighest = Color(0xFF284239),
            outline = Color(0xFF47665B),
            outlineVariant = Color(0xFF253B33),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF057D56),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFBDF5DB),
            onPrimaryContainer = Color(0xFF002114),
            secondary = Color(0xFF1D62B8),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFD6E4FF),
            onSecondaryContainer = Color(0xFF001B3E),
            tertiary = Color(0xFF9F6600),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFE3AA),
            onTertiaryContainer = Color(0xFF2C1900),
            background = Color(0xFFF3FAF7),
            onBackground = Color(0xFF12231D),
            surface = Color(0xFFFAFEFC),
            onSurface = Color(0xFF12231D),
            surfaceVariant = Color(0xFFE0EFE9),
            onSurfaceVariant = Color(0xFF405950),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFECF5F1),
            surfaceContainer = Color(0xFFE4F0EB),
            surfaceContainerHigh = Color(0xFFDAE8E2),
            surfaceContainerHighest = Color(0xFFCEE0D9),
            outline = Color(0xFF6B857C),
            outlineVariant = Color(0xFFC3D7CF),
        )
    }

    ColorPalette.AMBRE -> if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFFFFBA42),
            onPrimary = Color(0xFF3E2600),
            primaryContainer = Color(0xFF613E00),
            onPrimaryContainer = Color(0xFFFFE2B0),
            secondary = Color(0xFFF472B6),
            onSecondary = Color(0xFF4F072D),
            secondaryContainer = Color(0xFF701B46),
            onSecondaryContainer = Color(0xFFFFD8EA),
            tertiary = Color(0xFF56CCF2),
            onTertiary = Color(0xFF003242),
            tertiaryContainer = Color(0xFF004F68),
            onTertiaryContainer = Color(0xFFC7EEFF),
            background = Color(0xFF15100C),
            onBackground = Color(0xFFF7EEE6),
            surface = Color(0xFF1C1611),
            onSurface = Color(0xFFF7EEE6),
            surfaceVariant = Color(0xFF2F251D),
            onSurfaceVariant = Color(0xFFCBBBA9),
            surfaceContainerLowest = Color(0xFF0F0B08),
            surfaceContainerLow = Color(0xFF201913),
            surfaceContainer = Color(0xFF271F17),
            surfaceContainerHigh = Color(0xFF32281F),
            surfaceContainerHighest = Color(0xFF3F3327),
            outline = Color(0xFF6B5847),
            outlineVariant = Color(0xFF3B2F25),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFC26A00),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFE3BC),
            onPrimaryContainer = Color(0xFF321900),
            secondary = Color(0xFFAD2768),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFFD8E8),
            onSecondaryContainer = Color(0xFF3E0020),
            tertiary = Color(0xFF006D8D),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFC2EAFA),
            onTertiaryContainer = Color(0xFF001F2A),
            background = Color(0xFFFDF8F2),
            onBackground = Color(0xFF231A12),
            surface = Color(0xFFFFFCF9),
            onSurface = Color(0xFF231A12),
            surfaceVariant = Color(0xFFF3E7D8),
            onSurfaceVariant = Color(0xFF5D4C3B),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF9F1E7),
            surfaceContainer = Color(0xFFF3EADF),
            surfaceContainerHigh = Color(0xFFECE0D3),
            surfaceContainerHighest = Color(0xFFE3D5C5),
            outline = Color(0xFF8C7761),
            outlineVariant = Color(0xFFDECFC0),
        )
    }

    ColorPalette.MONO -> if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFFEF4754),
            onPrimary = Color(0xFF3F0008),
            primaryContainer = Color(0xFF6B101A),
            onPrimaryContainer = Color(0xFFFFD9DC),
            secondary = Color(0xFF94A3B8),
            onSecondary = Color(0xFF1E293B),
            secondaryContainer = Color(0xFF334155),
            onSecondaryContainer = Color(0xFFE2E8F0),
            tertiary = Color(0xFF6EA8CE),
            onTertiary = Color(0xFF0D2E42),
            tertiaryContainer = Color(0xFF1E4963),
            onTertiaryContainer = Color(0xFFD2E9F7),
            background = Color(0xFF0F1012),
            onBackground = Color(0xFFF1F2F4),
            surface = Color(0xFF16171B),
            onSurface = Color(0xFFF1F2F4),
            surfaceVariant = Color(0xFF26282E),
            onSurfaceVariant = Color(0xFFB5BAC4),
            surfaceContainerLowest = Color(0xFF0A0B0D),
            surfaceContainerLow = Color(0xFF191A1E),
            surfaceContainer = Color(0xFF1F2126),
            surfaceContainerHigh = Color(0xFF282B31),
            surfaceContainerHighest = Color(0xFF33363E),
            outline = Color(0xFF565A66),
            outlineVariant = Color(0xFF2E3138),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFC81E2B),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFDADE),
            onPrimaryContainer = Color(0xFF3E000A),
            secondary = Color(0xFF475569),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE2E8F0),
            onSecondaryContainer = Color(0xFF0F172A),
            tertiary = Color(0xFF2B6488),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFD3E9F7),
            onTertiaryContainer = Color(0xFF0A2435),
            background = Color(0xFFF7F7F5),
            onBackground = Color(0xFF16171A),
            surface = Color(0xFFFDFDFB),
            onSurface = Color(0xFF16171A),
            surfaceVariant = Color(0xFFE8E8E4),
            onSurfaceVariant = Color(0xFF505257),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF2F2EE),
            surfaceContainer = Color(0xFFECECE7),
            surfaceContainerHigh = Color(0xFFE5E5DF),
            surfaceContainerHighest = Color(0xFFDCDCD6),
            outline = Color(0xFF7C7E84),
            outlineVariant = Color(0xFFD1D1CC),
        )
    }
}

fun platformBrandColor(platform: String): Color = when (platform.trim().lowercase()) {
    "youtube", "youtube shorts" -> Color(0xFFFF2E43)
    "tiktok" -> Color(0xFF00C2CB)
    "instagram", "instagram reels" -> Color(0xFFE1306C)
    "x / twitter", "twitter", "x" -> Color(0xFF38BDF8)
    "twitch" -> Color(0xFF9146FF)
    "facebook" -> Color(0xFF1877F2)
    "linkedin" -> Color(0xFF0A66C2)
    "vimeo" -> Color(0xFF1AB7EA)
    "reddit" -> Color(0xFFFF4500)
    "pinterest" -> Color(0xFFE60023)
    "dailymotion" -> Color(0xFF0066DC)
    else -> Color(0xFF8B5CF6)
}

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF8B5CF6)): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val cleaned = hex.removePrefix("#")
        if (cleaned.length == 6) {
            Color(android.graphics.Color.parseColor("#$cleaned"))
        } else fallback
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

val PresetTagHexColors = listOf(
    "#FF4D6D",
    "#8B5CF6",
    "#0EA5E9",
    "#10B981",
    "#F59E0B",
    "#EC4899",
    "#14B8A6",
    "#6366F1",
    "#F97316",
    "#64748B",
)
