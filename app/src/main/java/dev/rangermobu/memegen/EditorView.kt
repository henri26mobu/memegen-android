package dev.rangermobu.memegen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Élément sélectionné sur l'aperçu. */
sealed class Sel {
    data class Text(val i: Int) : Sel()
    data class Pic(val i: Int) : Sel()
}

/** Aperçu du mème : un tap sélectionne, glisser déplace, la poignée en bas à droite redimensionne. */
class EditorView(c: Context, val meme: Meme) : View(c) {
    var bg: Bitmap = meme.image
    var sel: Sel? = null
    var onSelect: () -> Unit = {}
    var onCommit: () -> Unit = {}
    private var preview: Bitmap? = null
    private var cw = 1; private var ch = 1 // taille du canvas final
    private var ox = 0f; private var oy = 0f; private var pw = 1f; private var ph = 1f // zone d'affichage
    private var mode = 0 // 0 rien, 1 déplacer, 2 redimensionner
    private var moved = false
    private var gx = 0f; private var gy = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x99FFFFFF.toInt(); pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f) }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0x66000000 } // contraste sur fond blanc
    private val hot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFF3B82C4.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3B82C4.toInt() }
    private val d = resources.displayMetrics.density

    /** Recalcule l'aperçu (à appeler après chaque modification du mème ou du fond filtré). */
    fun refresh() {
        val g = canvasGeometry(meme.image.width, meme.image.height, meme.side, meme.bandFrac)
        cw = g[0]; ch = g[1]
        val m = 8 * d
        val k = min((width - 2 * m) / cw, (height - 2 * m) / ch).coerceAtLeast(0.01f)
        pw = cw * k; ph = ch * k; ox = (width - pw) / 2; oy = (height - ph) / 2
        preview = if (width > 0) Render.render(meme, bg, k) else null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { refresh() }

    /** Rectangle d'un élément en pixels de la vue : gauche, haut, droite, bas. */
    private fun rect(s: Sel): FloatArray {
        val (x, y, w, h) = when (s) {
            is Sel.Text -> meme.boxes[s.i].let { floatArrayOf(it.x, it.y, it.w, it.h) }
            is Sel.Pic -> meme.stickers[s.i].let { floatArrayOf(it.x, it.y, it.w, it.w * cw * it.image.height / it.image.width / ch) }
        }
        return floatArrayOf(ox + (x - w / 2) * pw, oy + (y - h / 2) * ph, ox + (x + w / 2) * pw, oy + (y + h / 2) * ph)
    }


    private fun locked(s: Sel) = when (s) { is Sel.Text -> meme.boxes[s.i].let { it.locked || it.hidden }; is Sel.Pic -> meme.stickers[s.i].let { it.locked || it.hidden } }

    override fun onDraw(cv: Canvas) {
        preview?.let { cv.drawBitmap(it, ox, oy, null) }
        for (i in meme.boxes.indices) if (!meme.boxes[i].hidden && sel != Sel.Text(i)) rect(Sel.Text(i)).let { cv.drawRect(it[0], it[1], it[2], it[3], shade); cv.drawRect(it[0], it[1], it[2], it[3], line) }
        for (i in meme.stickers.indices) if (!meme.stickers[i].hidden && sel != Sel.Pic(i)) rect(Sel.Pic(i)).let { cv.drawRect(it[0], it[1], it[2], it[3], shade); cv.drawRect(it[0], it[1], it[2], it[3], line) }
        sel?.let { val r = rect(it); cv.drawRect(r[0], r[1], r[2], r[3], hot); cv.drawCircle(r[2], r[3], 11 * d, fill) }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moved = false; mode = 0; gx = e.x; gy = e.y
                val s = sel
                if (s != null && !locked(s) && rect(s).let { hypot(e.x - it[2], e.y - it[3]) < 26 * d }) { mode = 2; return true }
                val hit = (meme.boxes.indices.reversed().map { Sel.Text(it) } + meme.stickers.indices.reversed().map { Sel.Pic(it) })
                    .firstOrNull { !locked(it) && rect(it).let { r -> e.x in r[0]..r[2] && e.y in r[1]..r[3] } }
                if (hit != sel) { sel = hit; onSelect(); invalidate() }
                mode = if (hit != null) 1 else 0
            }
            MotionEvent.ACTION_MOVE -> {
                val s = sel ?: return true
                if (mode == 0) return true
                if (!moved && abs(e.x - gx) + abs(e.y - gy) < 6 * d) return true
                moved = true
                if (mode == 1) {
                    val dx = (e.x - gx) / pw; val dy = (e.y - gy) / ph; gx = e.x; gy = e.y
                    when (s) {
                        is Sel.Text -> meme.boxes[s.i].let { it.x = (it.x + dx).coerceIn(0f, 1f); it.y = (it.y + dy).coerceIn(0f, 1f) }
                        is Sel.Pic -> meme.stickers[s.i].let { it.x = (it.x + dx).coerceIn(0f, 1f); it.y = (it.y + dy).coerceIn(0f, 1f) }
                    }
                } else {
                    val r = rect(s); val cx = (r[0] + r[2]) / 2; val cy = (r[1] + r[3]) / 2
                    when (s) {
                        is Sel.Text -> meme.boxes[s.i].let { it.w = (2 * (e.x - cx) / pw).coerceIn(0.05f, 1f); it.h = (2 * (e.y - cy) / ph).coerceIn(0.03f, 1f) }
                        is Sel.Pic -> meme.stickers[s.i].let { it.w = (2 * (e.x - cx) / pw).coerceIn(0.05f, 1f) }
                    }
                }
                refresh()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (moved) onCommit(); mode = 0 }
        }
        return true
    }
}
