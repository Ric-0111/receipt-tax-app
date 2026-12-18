package com.example.receipttax

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.receipttax.data.Category

/** 設定画面で変更できる項目。 */
data class Settings(
    val entLabel: String = Category.ENTERTAINMENT.label,
    val supLabel: String = Category.SUPPLIES.label,
    val entColor: Long = DEFAULT_ENT_COLOR,
    val supColor: Long = DEFAULT_SUP_COLOR,
    val flashEffect: Boolean = true,
    val haptic: Boolean = true,
    /** "LAST"（前回の続き）/ Category の name */
    val startCategory: String = "LAST",
    val lastCategory: String = Category.ENTERTAINMENT.name,
    val newestFirst: Boolean = true,
    /** "SYSTEM" / "LIGHT" / "DARK" */
    val theme: String = "SYSTEM",
    val csvPrefix: String = "経費一覧",
) {
    fun labelOf(c: Category): String = when (c) {
        Category.ENTERTAINMENT -> entLabel
        Category.SUPPLIES -> supLabel
    }.trim().ifEmpty { c.label }

    fun colorOf(c: Category): Color = Color(
        when (c) {
            Category.ENTERTAINMENT -> entColor
            Category.SUPPLIES -> supColor
        },
    )

    companion object {
        const val DEFAULT_ENT_COLOR = 0xFFFF7AB8 // ピンク
        const val DEFAULT_SUP_COLOR = 0xFF4FC3F7 // 水色
    }
}

/** 枠の色として選べる色。 */
val COLOR_CHOICES: List<Pair<String, Long>> = listOf(
    "ピンク" to 0xFFFF7AB8,
    "赤" to 0xFFFF5252,
    "オレンジ" to 0xFFFFA040,
    "黄" to 0xFFFFD54F,
    "緑" to 0xFF66D98A,
    "水色" to 0xFF4FC3F7,
    "青" to 0xFF5C8DFF,
    "紫" to 0xFFB388FF,
)

/** SharedPreferences に保存し、Compose から読める状態として公開する。 */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var data by mutableStateOf(load())
        private set

    fun update(change: (Settings) -> Settings) {
        data = change(data)
        save(data)
    }

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            entLabel = prefs.getString("entLabel", d.entLabel) ?: d.entLabel,
            supLabel = prefs.getString("supLabel", d.supLabel) ?: d.supLabel,
            entColor = prefs.getLong("entColor", d.entColor),
            supColor = prefs.getLong("supColor", d.supColor),
            flashEffect = prefs.getBoolean("flashEffect", d.flashEffect),
            haptic = prefs.getBoolean("haptic", d.haptic),
            startCategory = prefs.getString("startCategory", d.startCategory) ?: d.startCategory,
            lastCategory = prefs.getString("lastCategory", d.lastCategory) ?: d.lastCategory,
            newestFirst = prefs.getBoolean("sortNewestFirst", d.newestFirst),
            theme = prefs.getString("theme", d.theme) ?: d.theme,
            csvPrefix = prefs.getString("csvPrefix", d.csvPrefix) ?: d.csvPrefix,
        )
    }

    private fun save(s: Settings) {
        prefs.edit()
            .putString("entLabel", s.entLabel)
            .putString("supLabel", s.supLabel)
            .putLong("entColor", s.entColor)
            .putLong("supColor", s.supColor)
            .putBoolean("flashEffect", s.flashEffect)
            .putBoolean("haptic", s.haptic)
            .putString("startCategory", s.startCategory)
            .putString("lastCategory", s.lastCategory)
            .putBoolean("sortNewestFirst", s.newestFirst)
            .putString("theme", s.theme)
            .putString("csvPrefix", s.csvPrefix)
            .apply()
    }
}
