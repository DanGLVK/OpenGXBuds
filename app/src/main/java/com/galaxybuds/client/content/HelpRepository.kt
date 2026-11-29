package com.galaxybuds.client.content

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NoiseControlOff
import androidx.compose.material.icons.filled.SpatialAudio
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.ui.graphics.vector.ImageVector
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.device.DeviceSpec
import com.galaxybuds.client.device.Features
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Tip(
    val id: String,
    val icon: String = "",
    /** Empty means "every model". */
    val models: List<String> = emptyList(),
    val feature: String? = null,
    val title: Map<String, String> = emptyMap(),
    val body: Map<String, List<String>> = emptyMap(),
)

@Serializable
private data class TipsFile(val tips: List<Tip> = emptyList())

@Serializable
data class ManualBlock(
    val type: String = "p",
    val text: String = "",
    val items: List<String> = emptyList(),
)

@Serializable
data class ManualSection(
    val title: String = "",
    val blocks: List<ManualBlock> = emptyList(),
)

@Serializable
data class ManualChapter(
    val title: String,
    val sections: List<ManualSection> = emptyList(),
)

@Serializable
data class ManualDoc(
    val model: String = "",
    val lang: String = "",
    val chapters: List<ManualChapter> = emptyList(),
)

/** A manual plus the language it was actually found in. */
data class Manual(val doc: ManualDoc, val lang: String) {
    /** True when the requested language had no edition and the other one is shown. */
    fun isFallback(requested: String): Boolean = lang != requested
}

/**
 * Loads the bundled tips and user-manual pages.
 *
 * Both come from `assets/`, so nothing here needs a network connection: the
 * manual text is converted from Samsung's published PDFs by
 * `tools/manual/build_manuals.py` and the tip copy from the official app by
 * `tools/tips/extract_tips.py`.
 */
object HelpRepository {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var tipsCache: List<Tip>? = null

    private val manualCache = mutableMapOf<String, ManualDoc?>()

    fun tips(context: Context): List<Tip> {
        tipsCache?.let { return it }
        val loaded = runCatching {
            val text = context.assets.open("tips/tips.json").bufferedReader().use { it.readText() }
            json.decodeFromString<TipsFile>(text).tips
        }.getOrDefault(emptyList())
        tipsCache = loaded
        return loaded
    }

    /**
     * Tips that apply to the connected model. Tips gated on a [Features] entry
     * are dropped when the earbuds do not report it, so a Buds2 never shows the
     * stem-pinch gestures.
     */
    fun tipsFor(context: Context, model: Models, spec: DeviceSpec?): List<Tip> =
        tips(context).filter { tip ->
            val modelOk = tip.models.isEmpty() || tip.models.any { it == model.name }
            val featureOk = tip.feature?.let { name ->
                val feature = runCatching { Features.valueOf(name) }.getOrNull()
                feature != null && spec?.supports(feature) == true
            } ?: true
            modelOk && featureOk
        }

    /**
     * The manual for [model], preferring [lang] and falling back to whichever
     * edition exists (Buds Core, for example, only ships a Portuguese guide).
     */
    fun manual(context: Context, model: Models, lang: String): Manual? {
        for (candidate in listOf(lang, if (lang == "pt") "en" else "pt")) {
            val key = "${model.name}_$candidate"
            val cached = manualCache.containsKey(key)
            val doc = if (cached) manualCache[key] else loadManual(context, key).also {
                manualCache[key] = it
            }
            if (doc != null && doc.chapters.isNotEmpty()) return Manual(doc, candidate)
        }
        return null
    }

    private fun loadManual(context: Context, key: String): ManualDoc? = runCatching {
        val text = context.assets.open("manual/$key.json").bufferedReader().use { it.readText() }
        json.decodeFromString<ManualDoc>(text)
    }.getOrNull()

    /**
     * Whether this build carries any user guides at all.
     *
     * The guides are generated from Samsung's published PDFs and are not part of
     * the source tree, so a clone built without running `tools/make_assets.sh`
     * has none. The settings entry and the manual section are hidden in that
     * case instead of leading to an empty screen.
     */
    fun hasManuals(context: Context): Boolean = runCatching {
        context.assets.list("manual")?.any { it.endsWith(".json") } == true
    }.getOrDefault(false)

    /** Whether this build carries any tips. */
    fun hasTips(context: Context): Boolean = tips(context).isNotEmpty()

    /**
     * Samsung's support page for [model], used only when the build carries
     * guides for other models but not this one. The pages are keyed by SKU and
     * which SKU resolves depends on the region, so there is one per language.
     */
    fun supportPage(model: Models, lang: String): String? {
        val skus = SUPPORT_SKUS[model] ?: return null
        val (region, sku) = if (lang == "pt") "br" to skus.pt else "ca" to skus.en
        return "https://www.samsung.com/$region/support/model/$sku/#downloads"
    }

    private class SupportSkus(val en: String, val pt: String)

    private val SUPPORT_SKUS: Map<Models, SupportSkus> = mapOf(
        Models.Buds to SupportSkus("SM-R170NZKAXAC", "SM-R170NZKAZTO"),
        Models.BudsPlus to SupportSkus("SM-R175NZKAXAC", "SM-R175NZKAZTO"),
        Models.BudsLive to SupportSkus("SM-R180NZKAXAC", "SM-R180NZKAZTO"),
        Models.BudsPro to SupportSkus("SM-R190NZKAXAC", "SM-R190NZKPZTO"),
        Models.Buds2 to SupportSkus("SM-R177NZKAXAC", "SM-R177NZKPZTO"),
        Models.BudsCore to SupportSkus("SM-R410NZKAXAC", "SM-R410NZKAZTO"),
        Models.Buds2Pro to SupportSkus("SM-R510NZWAMEA", "SM-R510NZAPZTO"),
        Models.BudsFe to SupportSkus("SM-R400NZWAXAC", "SM-R400NZAPZTO"),
        Models.Buds3 to SupportSkus("SM-R530NZWAXAC", "SM-R530NZWAZTO"),
        Models.Buds3Pro to SupportSkus("SM-R630NZWAXAC", "SM-R630NZWAZTO"),
        Models.Buds3Fe to SupportSkus("SM-R420NZKAXAC", "SM-R420NZKAZTO"),
        Models.Buds4 to SupportSkus("SM-R540NZKAXAC", "SM-R540NZKAZTO"),
        Models.Buds4Pro to SupportSkus("SM-R640NZKAXAC", "SM-R640NZKAZTO"),
    )

    /** Locale language reduced to the editions we ship. */
    fun language(context: Context): String =
        if (context.resources.configuration.locales[0].language == "pt") "pt" else "en"

    fun icon(name: String): ImageVector = when (name) {
        "bluetooth" -> Icons.Default.Bluetooth
        "accessibility" -> Icons.Default.Accessibility
        "touch_app" -> Icons.Default.TouchApp
        "battery_charging_full" -> Icons.Default.BatteryChargingFull
        "battery_full" -> Icons.Default.BatteryFull
        "noise_control_off" -> Icons.Default.NoiseControlOff
        "surround_sound" -> Icons.Default.SurroundSound
        "spatial_audio" -> Icons.Default.SpatialAudio
        "health_and_safety" -> Icons.Default.HealthAndSafety
        "widgets" -> Icons.Default.Widgets
        "tune" -> Icons.Default.Tune
        else -> Icons.Default.Lightbulb
    }
}
