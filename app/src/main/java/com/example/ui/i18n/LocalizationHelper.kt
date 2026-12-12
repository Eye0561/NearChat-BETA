package com.example.ui.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

data class AppLanguage(
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val flagEmoji: String,
    val regionLabel: String,
    val isRtl: Boolean = false,
)

object SupportedLanguages {
    val all: List<AppLanguage> = listOf(
        AppLanguage(
            tag = "in",
            nativeName = "Bahasa Indonesia",
            englishName = "Indonesian",
            flagEmoji = "🇮🇩",
            regionLabel = "Indonesia",
        ),
        AppLanguage(
            tag = "en",
            nativeName = "English",
            englishName = "English",
            flagEmoji = "🇺🇸",
            regionLabel = "Global",
        ),
        AppLanguage(
            tag = "ms",
            nativeName = "Bahasa Melayu",
            englishName = "Malay",
            flagEmoji = "🇲🇾",
            regionLabel = "Malaysia · Brunei",
        ),
        AppLanguage(
            tag = "es",
            nativeName = "Español",
            englishName = "Spanish",
            flagEmoji = "🇪🇸",
            regionLabel = "España · LATAM",
        ),
        AppLanguage(
            tag = "fr",
            nativeName = "Français",
            englishName = "French",
            flagEmoji = "🇫🇷",
            regionLabel = "France · Global",
        ),
        AppLanguage(
            tag = "ja",
            nativeName = "日本語",
            englishName = "Japanese",
            flagEmoji = "🇯🇵",
            regionLabel = "日本",
        ),
        AppLanguage(
            tag = "ar",
            nativeName = "العربية",
            englishName = "Arabic",
            flagEmoji = "🇸🇦",
            regionLabel = "العالم العربي",
            isRtl = true,
        ),
    )

    fun findByTag(tag: String): AppLanguage {
        val normalized = when (tag.lowercase()) {
            "id" -> "in"
            else -> tag.lowercase()
        }
        return all.firstOrNull { it.tag == normalized } ?: all.first { it.tag == "en" }
    }

    fun localizedContext(base: Context, languageTag: String): Context {
        val lang = findByTag(languageTag.ifBlank { Locale.getDefault().language })
        val locale = Locale.Builder()
            .setLanguage(if (lang.tag == "in") "id" else lang.tag)
            .build()
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    fun systemDefaultOrFallback(): String {
        val sys = Locale.getDefault().language.lowercase()
        val normalized = if (sys == "id") "in" else sys
        return if (all.any { it.tag == normalized }) normalized else "en"
    }
}

val LocalAppResources = staticCompositionLocalOf<Resources> {
    error("LocalAppResources not initialized")
}

@Composable
@ReadOnlyComposable
fun appStr(@StringRes id: Int, vararg formatArgs: Any): String {
    val res = LocalAppResources.current
    return if (formatArgs.isEmpty()) {
        res.getString(id)
    } else {
        res.getString(id, *formatArgs)
    }
}
