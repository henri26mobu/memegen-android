package dev.rangermobu.memegen

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.roundToInt

object Render {
    private lateinit var faces: List<Typeface>

    fun init(a: AssetManager) { faces = listOf("anton", "sans", "serif", "mono").map { Typeface.createFromAsset(a, "$it.ttf") } }

    /** Filtres de l'image de fond (avant bandeau, textes, stickers). shortcut: flou par réduction/agrandissement, pas un vrai gaussien. */
    fun filtered(src: Bitmap, f: Filters): Bitmap {
        if (f.isNeutral) return src
        var out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(filterMatrix(f))) })
        if (f.blur > 0f) {
            val d = max(2, f.blur.toInt())
            val small = Bitmap.createScaledBitmap(out, max(1, out.width / d), max(1, out.height / d), true)
            out = Bitmap.createScaledBitmap(small, out.width, out.height, true)
        }
        return out
    }

    /** Dessine le mème à l'échelle [k] (1 = taille de l'image source). [bg] = fond déjà filtré. */
    fun render(m: Meme, bg: Bitmap, k: Float): Bitmap {
        val g = canvasGeometry(m.image.width, m.image.height, m.side, m.bandFrac)
        val w = max(1, (g[0] * k).roundToInt()); val h = max(1, (g[1] * k).roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFFFFFFFF.toInt())
        val bmp = Paint(Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(bg, null, RectF(g[2] * k, g[3] * k, (g[2] + m.image.width) * k, (g[3] + m.image.height) * k), bmp)
        val cw = w.toFloat(); val ch = h.toFloat()
        for (s in m.stickers) {
            if (s.hidden) continue
            val sw = max(1f, s.w * cw); val sh = max(1f, sw * s.image.height / s.image.width)
            c.drawBitmap(s.image, null, RectF(s.x * cw - sw / 2, s.y * ch - sh / 2, s.x * cw + sw / 2, s.y * ch + sh / 2), bmp)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; strokeJoin = Paint.Join.ROUND }
        for (b in m.boxes) {
            if (b.hidden || b.text.isBlank()) continue
            p.typeface = faces[b.font.coerceIn(0, faces.size - 1)]
            val text = if (b.uppercase) b.text.uppercase() else b.text
            val (px, lines) = fitText(text, max(b.w * cw, 8f), max(b.h * ch, 8f), b.size * ch) { s, str -> p.textSize = s; p.measureText(str) }
            p.textSize = px
            val lh = px * 1.1f
            val top = b.y * ch - lh * lines.size / 2
            val fm = p.fontMetrics
            for ((i, l) in lines.withIndex()) {
                val base = top + i * lh + lh / 2 - (fm.ascent + fm.descent) / 2
                if (b.outline > 0f) {
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2 * b.outline * px; p.color = b.outlineColor
                    c.drawText(l, b.x * cw, base, p)
                }
                p.style = Paint.Style.FILL; p.color = b.color
                c.drawText(l, b.x * cw, base, p)
            }
        }
        return out
    }
}
