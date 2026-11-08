package dev.rangermobu.memegen

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Logique pure (aucune classe Android) : testée en JUnit sur la JVM. Même contrat que model.rs / render.rs / filters.rs de la version Rust.

enum class Side { None, Top, Bottom, Left, Right }

class Filters(val brightness: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f, val hue: Float = 0f, val blur: Float = 0f) {
    fun copy(brightness: Float = this.brightness, contrast: Float = this.contrast, saturation: Float = this.saturation, hue: Float = this.hue, blur: Float = this.blur) =
        Filters(brightness, contrast, saturation, hue, blur)

    val isNeutral get() = brightness == 0f && contrast == 0f && saturation == 0f && hue == 0f && blur == 0f
}

val PRESETS = listOf(
    "Aucun" to Filters(),
    "Noir" to Filters(contrast = 0.2f, saturation = -1f),
    "Fané" to Filters(brightness = 0.1f, contrast = -0.2f, saturation = -0.4f),
    "Vapor" to Filters(brightness = 0.05f, saturation = 0.4f, hue = 40f),
    "Deep fry" to Filters(brightness = 0.1f, contrast = 0.9f, saturation = 0.9f),
)

/** Matrice 4×5 pour ColorMatrix : teinte, puis saturation autour de la luminance, luminosité, contraste (formules de filters.rs). */
fun filterMatrix(f: Filters): FloatArray {
    val r = Math.toRadians(f.hue.toDouble()); val s = sin(r).toFloat(); val c = cos(r).toFloat()
    val m = arrayOf(
        floatArrayOf(0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f),
        floatArrayOf(0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f),
        floatArrayOf(0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f),
    )
    val sat = 1f + f.saturation; val con = 1f + f.contrast
    val luma = floatArrayOf(0.299f, 0.587f, 0.114f)
    val out = FloatArray(20)
    for (i in 0..2) {
        for (k in 0..2) {
            var p = 0f
            for (j in 0..2) p += ((1f - sat) * luma[j] + if (i == j) sat else 0f) * m[j][k]
            out[i * 5 + k] = con * p
        }
        out[i * 5 + 4] = con * f.brightness * 255f + 128f * (1f - con)
    }
    out[18] = 1f
    return out
}

/** Taille du canvas final (bandeau inclus) et décalage de l'image dans ce canvas : (w, h, ox, oy). */
fun canvasGeometry(iw: Int, ih: Int, side: Side, frac: Float): IntArray {
    val horiz = side == Side.Left || side == Side.Right
    val band = if (side == Side.None) 0 else (frac * if (horiz) iw else ih).roundToInt()
    val w = if (horiz) iw + band else iw
    val h = if (horiz) ih else ih + band
    return intArrayOf(w, h, if (side == Side.Left) band else 0, if (side == Side.Top) band else 0)
}

/** Coupe le texte en lignes de largeur ≤ maxW (mots entiers, retours à la ligne conservés). */
fun wrap(text: String, maxW: Float, measure: (String) -> Float): List<String> {
    val lines = ArrayList<String>()
    for (para in text.lines()) {
        var cur = ""
        for (w in para.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (cur.isNotEmpty() && measure(t) > maxW) { lines += cur; cur = w } else cur = t
        }
        lines += cur
    }
    return lines
}

/** Plus grande taille (≤ maxPx) dont le texte tient dans bw×bh. Renvoie (taille, lignes). [measure] mesure une chaîne à une taille donnée. */
fun fitText(text: String, bw: Float, bh: Float, maxPx: Float, measure: (Float, String) -> Float): Pair<Float, List<String>> {
    var px = min(max(maxPx, 1f), bh)
    while (true) {
        val lines = wrap(text, bw) { measure(px, it) }
        val widest = lines.maxOfOrNull { measure(px, it) } ?: 0f
        if (px <= 6f || (widest <= bw && px * 1.1f * lines.size <= bh)) return px to lines
        px -= max(px * 0.04f, 1f)
    }
}

/** Zone (x, y, w, h) en fractions du canvas final où vit le texte du bandeau ; null sans bandeau. */
fun bandBoxRect(side: Side, bh: Float): FloatArray? {
    val k = 1f + bh
    return when (side) {
        Side.Top -> floatArrayOf(0.5f, bh / 2f / k, 0.95f, bh / k)
        Side.Bottom -> floatArrayOf(0.5f, (1f + bh / 2f) / k, 0.95f, bh / k)
        Side.Left -> floatArrayOf(bh / 2f / k, 0.5f, bh / k * 0.95f, 0.95f)
        Side.Right -> floatArrayOf((1f + bh / 2f) / k, 0.5f, bh / k * 0.95f, 0.95f)
        Side.None -> null
    }
}
