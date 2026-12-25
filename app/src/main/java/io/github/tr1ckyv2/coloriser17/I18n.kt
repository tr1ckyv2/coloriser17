package io.github.tr1ckyv2.coloriser17

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Translates the UI texts of the ported Coloriser 17 Compose panel (en, tr, zh-CN, ru). */
internal object I18n {
    private const val PREFS = "coloriser17"
    private const val KEY = "app_language"

    private class Entry(val en: String, val tr: String, val ru: String)

    private var map: Map<String, Entry> = emptyMap()
    private var app: Context? = null
    var lang: String = "en"
        private set

    val isChinese: Boolean get() = lang == "zh"

    fun init(context: Context) {
        app = context.applicationContext
        load(context)
        lang = resolve(context)
    }

    fun resolve(context: Context): String {
        val choice = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "") ?: ""
        if (choice == "en" || choice == "zh-CN" || choice == "ru" || choice == "tr") {
            return if (choice == "zh-CN") "zh" else choice
        }
        val system = context.resources.configuration.locales[0].language
        return when (system) {
            "tr" -> "tr"
            "ru" -> "ru"
            "zh" -> "zh"
            else -> "en"
        }
    }

    fun savedChoice(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun setLanguage(context: Context, code: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, code).apply()
        lang = when (code) {
            "zh-CN" -> "zh"
            "en", "ru", "tr" -> code
            else -> resolve(context)
        }
    }

    fun localeFor(choice: String, system: Locale): Locale = when (choice) {
        "en" -> Locale.US
        "zh-CN" -> Locale.forLanguageTag("zh-CN")
        "ru" -> Locale.forLanguageTag("ru")
        "tr" -> Locale.forLanguageTag("tr")
        else -> when (system.language) {
            "tr" -> Locale.forLanguageTag("tr")
            "ru" -> Locale.forLanguageTag("ru")
            "zh" -> Locale.forLanguageTag("zh-CN")
            else -> Locale.US
        }
    }

    private fun load(context: Context) {
        if (map.isNotEmpty()) return
        runCatching {
            val result = HashMap<String, Entry>()
            context.resources.openRawResource(dev.coloriser17.R.raw.ui_translations)
                .bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.isBlank() || line.startsWith("#")) return@forEach
                        val p = line.split("||")
                        if (p.size >= 4) result[p[0]] = Entry(p[1], p[2], p[3])
                    }
                }
            map = result
        }
    }

    fun t(text: String): String {
        if (text.isEmpty() || lang == "zh") return text
        map[text]?.let { e ->
            return when (lang) {
                "en" -> e.en
                "tr" -> e.tr
                "ru" -> e.ru
                else -> text
            }
        }
        return dynamic(text)
    }

    private fun pick(en: String, tr: String, ru: String) = when (lang) {
        "en" -> en
        "tr" -> tr
        "ru" -> ru
        else -> en
    }

    private fun dynamic(s: String): String {
        var m = Regex("^已选 (\\d+) 项$").matchEntire(s)
        if (m != null) return pick("Selected ${m.groupValues[1]}", "Seçili ${m.groupValues[1]}",
            "Выбрано: ${m.groupValues[1]}")
        m = Regex("^(\\d+) 项已调整$").matchEntire(s)
        if (m != null) return pick("${m.groupValues[1]} adjusted", "${m.groupValues[1]} değiştirildi",
            "Изменено: ${m.groupValues[1]}")
        m = Regex("^跟随时钟 (\\d+)%$").matchEntire(s)
        if (m != null) return pick("Follows clock ${m.groupValues[1]}%", "Saatle ${m.groupValues[1]}%",
            "За часами ${m.groupValues[1]}%")
        m = Regex("^横条 (\\d+) dp$").matchEntire(s)
        if (m != null) return pick("Bar ${m.groupValues[1]} dp", "Çubuk ${m.groupValues[1]} dp",
            "Полоса ${m.groupValues[1]} dp")
        m = Regex("^横条长度$").matchEntire(s)
        if (m != null) return pick("Bar length", "Çubuk uzunluğu", "Длина полосы")
        m = Regex("^跟随时钟 (\\d+)%$").matchEntire(s)
        if (m != null) return ""
        m = Regex("^已选 (\\d+) 项$").matchEntire(s)
        if (m != null) return ""
        m = Regex("^推荐  ·  $").matchEntire(s)
        if (m != null) return pick("Featured  ·  ", "Önerilen  ·  ", "Рекомендуем  ·  ")
        m = Regex("^使用 (\\d+) 次  ·  收藏 (\\d+) 次$").matchEntire(s)
        if (m != null) return pick("Used ${m.groupValues[1]} times  ·  Saved ${m.groupValues[2]} times",
            "${m.groupValues[1]} kez kullanıldı  ·  ${m.groupValues[2]} kez kaydedildi",
            "Использований: ${m.groupValues[1]}  ·  Сохранений: ${m.groupValues[2]}")
        m = Regex("^推荐  ·  使用 (\\d+) 次  ·  收藏 (\\d+) 次$").matchEntire(s)
        if (m != null) return pick("Featured  ·  Used ${m.groupValues[1]} times  ·  Saved ${m.groupValues[2]} times",
            "Önerilen  ·  ${m.groupValues[1]} kez kullanıldı  ·  ${m.groupValues[2]} kez kaydedildi",
            "Рекомендуем  ·  Использований: ${m.groupValues[1]}  ·  Сохранений: ${m.groupValues[2]}")
        m = Regex("^已选 (\\d+) 项$").matchEntire(s)
        if (m != null) return ""
        m = Regex("^(\\d+) 项显示设置$").matchEntire(s)
        if (m != null) return pick("${m.groupValues[1]} display settings", "${m.groupValues[1]} görünüm ayarı",
            "Настроек отображения: ${m.groupValues[1]}")
        m = Regex("^(\\d+) 项布局参数$").matchEntire(s)
        if (m != null) return pick("${m.groupValues[1]} layout parameters", "${m.groupValues[1]} düzen ayarı",
            "Параметров макета: ${m.groupValues[1]}")
        m = Regex("^ · (\\d+) 项显示设置$").matchEntire(s)
        if (m != null) return pick(" · ${m.groupValues[1]} display settings", " · ${m.groupValues[1]} görünüm ayarı",
            " · Настроек отображения: ${m.groupValues[1]}")
        m = Regex("^编辑「(.+)」$").matchEntire(s)
        if (m != null) return pick("Edit \"${m.groupValues[1]}\"", "\"${m.groupValues[1]}\" düzenle",
            "Изменить «${m.groupValues[1]}»")
        m = Regex("^删除预设？$").matchEntire(s)
        if (m != null) return pick("Delete preset?", "Ön ayar silinsin mi?", "Удалить пресет?")
        m = Regex("^删除公开预设？$").matchEntire(s)
        if (m != null) return pick("Delete public preset?", "Herkese açık ön ayar silinsin mi?",
            "Удалить публичный пресет?")
        m = Regex("^以管理员身份删除？$").matchEntire(s)
        if (m != null) return pick("Delete as admin?", "Yönetici olarak silinsin mi?", "Удалить как админ?")
        m = Regex("^确认删除$").matchEntire(s)
        if (m != null) return pick("Delete", "Sil", "Удалить")
        m = Regex("^(.+)布局$").matchEntire(s)
        if (m != null) return pick("${t(m.groupValues[1])} layout", "${t(m.groupValues[1])} düzeni",
            "Макет ${t(m.groupValues[1])}")
        m = Regex("^我的收藏 · (\\d+)$").matchEntire(s)
        if (m != null) return pick("Saved · ${m.groupValues[1]}", "Kaydedilenler · ${m.groupValues[1]}",
            "Избранное · ${m.groupValues[1]}")
        m = Regex("^发现新版本 v(.+)$").matchEntire(s)
        if (m != null) return pick("New version v${m.groupValues[1]}", "Yeni sürüm v${m.groupValues[1]}",
            "Новая версия v${m.groupValues[1]}")
        m = Regex("^暂无新版本 · 当前版本 v(.+)$").matchEntire(s)
        if (m != null) return pick("Up to date · v${m.groupValues[1]}", "Güncel · v${m.groupValues[1]}",
            "Актуальная версия v${m.groupValues[1]}")
        m = Regex("^运行保护 · (.+)$").matchEntire(s)
        if (m != null) return pick("Protection active · ${m.groupValues[1]}",
            "Koruma etkin · ${m.groupValues[1]}", "Защита активна · ${m.groupValues[1]}")
        m = Regex("^(.+)字重$").matchEntire(s)
        if (m != null) return pick("${m.groupValues[1]} weight", "${m.groupValues[1]} kalınlığı",
            "Толщина ${m.groupValues[1]}")
        m = Regex("^减小(.+)$").matchEntire(s)
        if (m != null) return pick("Decrease ${m.groupValues[1]}", "${m.groupValues[1]} azalt",
            "Уменьшить ${m.groupValues[1]}")
        m = Regex("^增大(.+)$").matchEntire(s)
        if (m != null) return pick("Increase ${m.groupValues[1]}", "${m.groupValues[1]} artır",
            "Увеличить ${m.groupValues[1]}")
        m = Regex("^「(.+)」 · (.+)\\n(.+) · #(\\d+)\\n\\n(.+)$").matchEntire(s)
        if (m != null) return pick(
            "\"${m.groupValues[1]}\" · ${m.groupValues[2]}\n${m.groupValues[3]} · #${m.groupValues[4]}\n\nThis preset is removed from the community and featured lists. This cannot be undone. Saved local copies stay.",
            "\"${m.groupValues[1]}\" · ${m.groupValues[2]}\n${m.groupValues[3]} · #${m.groupValues[4]}\n\nBu ön ayar topluluk ve önerilenler listesinden kaldırılır. Geri alınamaz. Kayıtlı yerel kopya kalır.",
            "«${m.groupValues[1]}» · ${m.groupValues[2]}\n${m.groupValues[3]} · #${m.groupValues[4]}\n\nПресет будет удалён из сообщества и рекомендаций. Отменить нельзя. Сохранённая локальная копия останется.")
        m = Regex("^(.+) · (.+)\\n(\\d+) dpi · (\\d+) 项布局参数(.*)$").matchEntire(s)
        if (m != null) {
            val rest = if (m.groupValues[5].isEmpty()) "" else pick(
                " · ${m.groupValues[5].trim().removePrefix("· ")}",
                " · ${m.groupValues[5].trim().removePrefix("· ")}",
                " · ${m.groupValues[5].trim().removePrefix("· ")}")
            return "${m.groupValues[1]} · ${m.groupValues[2]}\n${m.groupValues[3]} dpi · " +
                pick("${m.groupValues[4]} layout parameters", "${m.groupValues[4]} düzen ayarı",
                    "Параметров макета: ${m.groupValues[4]}")
        }
        m = Regex("^推荐  ·  (.*)$").matchEntire(s)
        if (m != null) return pick("Featured  ·  ${m.groupValues[1]}", "Önerilen  ·  ${m.groupValues[1]}",
            "Рекомендуем  ·  ${m.groupValues[1]}")
        m = Regex("^(.+)  ·  同机型$").matchEntire(s)
        if (m != null) return "${m.groupValues[1]}  ·  " + pick("Same model", "Aynı model", "Та же модель")
        m = Regex("^(自动|手动) (.+)$").matchEntire(s)
        if (m != null) return pick("Auto ", "Otomatik ", "Авто ") .let {
            val lang = lang
            val head = when (lang) { "tr" -> "Otomatik "; "ru" -> "Авто "; else -> "Auto " }
            val headM = when (lang) { "tr" -> "Elle "; "ru" -> "Вручную "; else -> "Manual " }
            (if (m.groupValues[1] == "自动") head else headM) + t(m.groupValues[2])
        }
        m = Regex("^一加 (.+)$").matchEntire(s)
        if (m != null) return pick("OnePlus ${m.groupValues[1]}", "OnePlus ${m.groupValues[1]}", "OnePlus ${m.groupValues[1]}")
        m = Regex("^旧版 · 仅布局参数$").matchEntire(s)
        if (m != null) return pick("Legacy · layout only", "Eski · yalnız düzen", "Старый · только макет")
        return s
    }
}
