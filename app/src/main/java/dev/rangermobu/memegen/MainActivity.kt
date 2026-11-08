package dev.rangermobu.memegen

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

/** Copie de l'état éditable pour annuler / rétablir (les bitmaps sont partagés). */
private class Snap(val image: Bitmap, val filters: Filters, val side: Side, val bandFrac: Float, val boxes: List<TextBox>, val stickers: List<Sticker>, val bandBox: Int?)

// UI en Views construites en code : aucun layout XML, aucune dépendance.
class MainActivity : Activity() {
    private val ACCENT = 0xFF3B82C4.toInt(); private val DIM = 0xFF8A93A0.toInt(); private val LINE = 0xFF2E3540.toInt(); private val CHIP = 0xFF222831.toInt(); private val BG = 0xFF1A1D23.toInt()
    private val COLORS = intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFD60A.toInt(), 0xFFE5534B.toInt(), 0xFF3B82C4.toInt(), 0xFF4BC26B.toInt())
    private val h = Handler(Looper.getMainLooper())
    private lateinit var meme: Meme
    private lateinit var ed: EditorView
    private lateinit var panel: LinearLayout
    private lateinit var status: TextView
    private lateinit var undoBtn: TextView
    private lateinit var redoBtn: TextView
    private var tab = 0
    private val tabChips = ArrayList<TextView>()
    private val undo = ArrayList<Snap>(); private val redo = ArrayList<Snap>()
    private lateinit var committed: Snap

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private fun say(t: String) = runOnUiThread { status.text = t }

    private fun shape(fill: Int, stroke: Boolean = false, r: Int = 999) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(r).toFloat(); if (stroke) setStroke(1, LINE) }

    private fun chip(t: String, primary: Boolean = false, on: Boolean = false, f: () -> Unit) = TextView(this).apply {
        text = t; textSize = 13f; setPadding(dp(14), dp(9), dp(14), dp(9)); gravity = Gravity.CENTER
        setTextColor(if (primary || on) Color.WHITE else 0xFFE8ECE9.toInt())
        background = shape(if (primary || on) ACCENT else CHIP, !(primary || on))
        setOnClickListener { f() }
    }

    private fun row(vararg v: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(this@MainActivity).apply { for (x in v) addView(x, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }) })
    }

    private fun label(t: String) = TextView(this).apply { text = t; textSize = 12f; setTextColor(DIM); setPadding(0, dp(8), 0, dp(2)) }

    private fun slider(name: String, min: Float, max: Float, v: Float, fmt: (Float) -> String = { "%.0f".format(it * 100) }, set: (Float) -> Unit): View {
        val value = TextView(this).apply { textSize = 12f; setTextColor(DIM); gravity = Gravity.END; text = fmt(v) }
        val bar = SeekBar(this).apply {
            this.max = 1000; progress = ((v - min) / (max - min) * 1000).toInt()
            progressTintList = android.content.res.ColorStateList.valueOf(ACCENT); thumbTintList = progressTintList
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar, p: Int, user: Boolean) { if (!user) return; val x = min + (max - min) * p / 1000f; value.text = fmt(x); set(x) }
                override fun onStartTrackingTouch(b: SeekBar) {}
                override fun onStopTrackingTouch(b: SeekBar) { commit() }
            })
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply { text = name; textSize = 13f; setTextColor(DIM) }, LinearLayout.LayoutParams(dp(96), -2))
            addView(bar, LinearLayout.LayoutParams(0, dp(40), 1f)); addView(value, LinearLayout.LayoutParams(dp(44), -2))
        }
    }

    private fun colors(cur: Int, set: (Int) -> Unit) = row(*COLORS.map { c ->
        View(this).apply {
            background = GradientDrawable().apply { setColor(c); shape = GradientDrawable.OVAL; setStroke(dp(if (c == cur) 3 else 1), if (c == cur) ACCENT else LINE) }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { set(c); commit(); showTab() }
        }
    }.toTypedArray())

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Render.init(assets)
        meme = Meme(Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF808080.toInt()) })
        meme.boxes += TextBox(y = 0.1f); meme.boxes += TextBox(y = 0.9f)
        ed = EditorView(this, meme)
        ed.onSelect = { if (tab == 0) showTab() }
        ed.onCommit = { commit() }
        committed = snap()

        listOf("Texte", "Calques", "Bandeau", "Filtres", "Photo").forEachIndexed { i, n -> tabChips += chip(n) { tab = i; showTab() } }
        undoBtn = chip("↶") { undo() }; redoBtn = chip("↷") { redo() }
        val top = LinearLayout(this).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8)); gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply { text = "memegen"; textSize = 18f; setTextColor(Color.WHITE); typeface = android.graphics.Typeface.DEFAULT_BOLD })
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(undoBtn, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }); addView(redoBtn, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
            addView(chip("Exporter", true) { exportDialog() })
        }
        val tabs = row(*tabChips.toTypedArray())
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(4), dp(12), dp(8)) }
        status = TextView(this).apply { textSize = 12f; setTextColor(DIM); setPadding(dp(12), 0, dp(12), dp(6)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(BG)
            addView(top); addView(ed, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(LinearLayout(this@MainActivity).apply { setPadding(dp(12), dp(8), dp(12), dp(4)); addView(tabs) })
            addView(ScrollView(this@MainActivity).apply { addView(panel) }, LinearLayout.LayoutParams(-1, dp(230)))
            addView(status)
            @Suppress("DEPRECATION")
            setOnApplyWindowInsetsListener { v, i -> v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom); i }
        }
        setContentView(root)
        showTab(); updateUndo()
        handle(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }

    @Suppress("DEPRECATION")
    private fun handle(i: Intent) {
        val uri = when (i.action) { Intent.ACTION_SEND -> i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM); Intent.ACTION_VIEW -> i.data; else -> null } ?: return
        openBackground(uri)
    }

    // ---------- état, annuler / rétablir ----------

    private fun snap() = Snap(meme.image, meme.filters, meme.side, meme.bandFrac, meme.boxes.map { it.copy() }, meme.stickers.map { it.copy() }, meme.bandBox)

    private fun restore(s: Snap) {
        meme.image = s.image; meme.filters = s.filters; meme.side = s.side; meme.bandFrac = s.bandFrac; meme.bandBox = s.bandBox
        meme.boxes.clear(); meme.boxes += s.boxes.map { it.copy() }
        meme.stickers.clear(); meme.stickers += s.stickers.map { it.copy() }
        committed = s; ed.sel = null; update(); showTab(); updateUndo()
    }

    private fun commit() {
        undo += committed; if (undo.size > 50) undo.removeAt(0)
        redo.clear(); committed = snap(); updateUndo()
    }

    private fun undo() { if (undo.isEmpty()) return; redo += committed; restore(undo.removeAt(undo.size - 1)) }
    private fun redo() { if (redo.isEmpty()) return; undo += committed; restore(redo.removeAt(redo.size - 1)) }
    private fun updateUndo() { undoBtn.alpha = if (undo.isEmpty()) .4f else 1f; redoBtn.alpha = if (redo.isEmpty()) .4f else 1f }

    /** Recalcule le fond filtré puis l'aperçu. */
    private fun update() { ed.bg = Render.filtered(meme.image, meme.filters); ed.refresh() }

    // ---------- panneaux ----------

    private fun showTab() {
        tabChips.forEachIndexed { i, t -> t.setTextColor(if (i == tab) Color.WHITE else 0xFFE8ECE9.toInt()); t.background = shape(if (i == tab) ACCENT else CHIP, i != tab) }
        panel.removeAllViews()
        when (tab) { 0 -> textPanel(); 1 -> layersPanel(); 2 -> bandPanel(); 3 -> filterPanel(); else -> photoPanel() }
    }

    private fun textPanel() {
        val s = ed.sel
        panel.addView(row(chip("+ Texte") { meme.boxes += TextBox(y = 0.5f); ed.sel = Sel.Text(meme.boxes.size - 1); commit(); ed.refresh(); showTab() },
            chip("Dupliquer") { dup() }, chip("Supprimer") { del() }))
        if (s == null) { panel.addView(label("Touche un texte ou un sticker sur l'image pour le modifier ; glisse pour le déplacer, tire la poignée bleue pour le redimensionner.")); return }
        if (s is Sel.Text) {
            val b = meme.boxes[s.i]
            panel.addView(EditText(this).apply {
                setText(b.text); hint = "Texte"; setTextColor(Color.WHITE); setHintTextColor(DIM); minLines = 1; maxLines = 4
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(e: Editable?) { b.text = e.toString(); ed.refresh(); h.removeCallbacks(commitR); h.postDelayed(commitR, 700) }
                    override fun beforeTextChanged(a: CharSequence?, x: Int, y: Int, z: Int) {}
                    override fun onTextChanged(a: CharSequence?, x: Int, y: Int, z: Int) {}
                })
            })
            panel.addView(row(*FONTS.mapIndexed { i, n -> chip(n, on = b.font == i) { b.font = i; commit(); ed.refresh(); showTab() } }.toTypedArray()))
            panel.addView(slider("Taille max", 0.02f, 0.4f, b.size) { b.size = it; ed.refresh() })
            panel.addView(slider("Contour", 0f, 0.3f, b.outline) { b.outline = it; ed.refresh() })
            panel.addView(label("Couleur du texte")); panel.addView(colors(b.color) { b.color = it; ed.refresh() })
            panel.addView(label("Couleur du contour")); panel.addView(colors(b.outlineColor) { b.outlineColor = it; ed.refresh() })
            panel.addView(row(chip("MAJUSCULES", on = b.uppercase) { b.uppercase = !b.uppercase; commit(); ed.refresh(); showTab() }))
        } else if (s is Sel.Pic) {
            val p = meme.stickers[s.i]
            panel.addView(slider("Largeur", 0.05f, 1f, p.w) { p.w = it; ed.refresh() })
        }
    }

    private val commitR = Runnable { commit() }

    private fun dup() {
        when (val s = ed.sel) {
            is Sel.Text -> { meme.boxes += meme.boxes[s.i].copy().also { it.x = min(1f, it.x + .03f); it.y = min(1f, it.y + .03f) }; ed.sel = Sel.Text(meme.boxes.size - 1) }
            is Sel.Pic -> { meme.stickers += meme.stickers[s.i].copy().also { it.x = min(1f, it.x + .03f); it.y = min(1f, it.y + .03f) }; ed.sel = Sel.Pic(meme.stickers.size - 1) }
            null -> return
        }
        commit(); ed.refresh(); showTab()
    }

    private fun del() {
        when (val s = ed.sel) {
            is Sel.Text -> { meme.boxes.removeAt(s.i); meme.bandBox = meme.bandBox?.let { if (it == s.i) null else if (it > s.i) it - 1 else it } }
            is Sel.Pic -> meme.stickers.removeAt(s.i)
            null -> return
        }
        ed.sel = null; commit(); ed.refresh(); showTab()
    }

    private fun layersPanel() {
        fun item(name: String, sel: Boolean, hidden: Boolean, locked: Boolean, onSel: () -> Unit, onHide: () -> Unit, onLock: () -> Unit, up: (() -> Unit)?, down: (() -> Unit)?) = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(chip(name, on = sel) { onSel() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
            addView(chip(if (hidden) "Masqué" else "Visible", on = hidden) { onHide() }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            addView(chip(if (locked) "Verrouillé" else "Libre", on = locked) { onLock() }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            addView(chip("↑") { up?.invoke() }.apply { alpha = if (up == null) .4f else 1f }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            addView(chip("↓") { down?.invoke() }.apply { alpha = if (down == null) .4f else 1f })
        }
        fun after() { commit(); ed.refresh(); showTab() }
        panel.addView(label("Textes (dessinés au-dessus)"))
        val nb = meme.boxes.size
        for (i in nb - 1 downTo 0) {
            val b = meme.boxes[i]
            panel.addView(item(b.text.ifBlank { "Texte #${i + 1}" }.take(14), ed.sel == Sel.Text(i), b.hidden, b.locked, { ed.sel = Sel.Text(i); ed.invalidate(); showTab() },
                { b.hidden = !b.hidden; after() }, { b.locked = !b.locked; after() },
                if (i + 1 < nb) ({ swapBoxes(i, i + 1) }) else null, if (i > 0) ({ swapBoxes(i, i - 1) }) else null))
        }
        panel.addView(label("Stickers (sous les textes)"))
        val ns = meme.stickers.size
        for (i in ns - 1 downTo 0) {
            val p = meme.stickers[i]
            panel.addView(item("Sticker #${i + 1}", ed.sel == Sel.Pic(i), p.hidden, p.locked, { ed.sel = Sel.Pic(i); ed.invalidate(); showTab() },
                { p.hidden = !p.hidden; after() }, { p.locked = !p.locked; after() },
                if (i + 1 < ns) ({ meme.stickers.add(i + 1, meme.stickers.removeAt(i)); after() }) else null,
                if (i > 0) ({ meme.stickers.add(i - 1, meme.stickers.removeAt(i)); after() }) else null))
        }
        panel.addView(row(chip("Tout effacer") { meme.boxes.clear(); meme.stickers.clear(); meme.bandBox = null; ed.sel = null; after() }))
    }

    private fun swapBoxes(i: Int, j: Int) {
        java.util.Collections.swap(meme.boxes, i, j)
        meme.bandBox = meme.bandBox?.let { if (it == i) j else if (it == j) i else it }
        ed.sel = ed.sel?.let { s -> if (s is Sel.Text) Sel.Text(if (s.i == i) j else if (s.i == j) i else s.i) else s }
        commit(); ed.refresh(); showTab()
    }

    /** Place (ou crée) la zone de texte noire, sans contour, au centre du bandeau. */
    private fun placeBandBox() {
        val r = bandBoxRect(meme.side, meme.bandFrac) ?: return
        val i = meme.bandBox?.takeIf { it < meme.boxes.size } ?: run {
            meme.boxes += TextBox(color = 0xFF000000.toInt(), outline = 0f); meme.bandBox = meme.boxes.size - 1; meme.boxes.size - 1
        }
        meme.boxes[i].let { it.x = r[0]; it.y = r[1]; it.w = r[2]; it.h = r[3] }
    }

    private fun bandPanel() {
        panel.addView(row(*listOf(Side.None to "Aucun", Side.Top to "Haut", Side.Bottom to "Bas", Side.Left to "Gauche", Side.Right to "Droite").map { (s, n) ->
            chip(n, on = meme.side == s) { meme.side = s; placeBandBox(); commit(); ed.refresh(); showTab() }
        }.toTypedArray()))
        panel.addView(slider("Épaisseur", 0.05f, 1f, meme.bandFrac) { meme.bandFrac = it; placeBandBox(); ed.refresh() })
        panel.addView(label("Un bandeau blanc d'un seul côté, avec une zone de texte noire prête à remplir."))
    }

    private fun filterPanel() {
        panel.addView(row(*PRESETS.map { (n, f) -> chip(n, on = false) { meme.filters = f; update(); commit(); showTab() } }.toTypedArray()))
        val f = meme.filters
        fun s(n: String, mn: Float, mx: Float, v: Float, fmt: (Float) -> String, set: (Filters, Float) -> Filters) =
            panel.addView(slider(n, mn, mx, v, fmt) { meme.filters = set(meme.filters, it); update() })
        s("Luminosité", -1f, 1f, f.brightness, { "%.0f".format(it * 100) }) { a, x -> a.copy(brightness = x) }
        s("Contraste", -1f, 1f, f.contrast, { "%.0f".format(it * 100) }) { a, x -> a.copy(contrast = x) }
        s("Saturation", -1f, 1f, f.saturation, { "%.0f".format(it * 100) }) { a, x -> a.copy(saturation = x) }
        s("Teinte", -180f, 180f, f.hue, { "%.0f°".format(it) }) { a, x -> a.copy(hue = x) }
        s("Flou", 0f, 20f, f.blur, { "%.0f".format(it) }) { a, x -> a.copy(blur = x) }
    }

    private fun photoPanel() {
        panel.addView(row(chip("Ouvrir une photo", true) { pick(1) }, chip("Coller") { paste() }, chip("Récentes") { gallery() }, chip("+ Sticker") { pick(2) }))
        panel.addView(label("Les photos ouvertes sont gardées dans « Récentes » (30 max). Tu peux aussi partager une image vers memegen depuis la Galerie."))
    }

    // ---------- images ----------

    @Suppress("DEPRECATION")
    private fun pick(code: Int) = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), code)

    @Deprecated("pas d'AndroidX : API Activity classique")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        if (req == 1) openBackground(uri) else addSticker(uri)
    }

    private fun paste() {
        val u = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.uri
        if (u == null) say("Aucune image dans le presse-papiers") else openBackground(u)
    }

    /** Décode en limitant le plus grand côté à [maxSide] et applique la rotation EXIF. */
    private fun decode(uri: Uri, maxSide: Int): Bitmap {
        val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var s = 1
        while (max(o.outWidth, o.outHeight) / s > maxSide) s *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
            ?: throw IllegalArgumentException("image illisible ou format non supporté")
        val deg = when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
        return if (deg == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg) }, true)
    }

    private fun setBackground(b: Bitmap, remember: Boolean) {
        if (remember) saveRecent(b)
        meme.image = b; update(); commit()
    }

    private fun openBackground(uri: Uri) = try { setBackground(decode(uri, 2048), true) } catch (e: Throwable) { say("Ouverture impossible : ${e.message ?: e.javaClass.simpleName}") }

    private fun addSticker(uri: Uri) = try {
        meme.stickers += Sticker(decode(uri, 1024)); ed.sel = Sel.Pic(meme.stickers.size - 1); commit(); ed.refresh(); tab = 0; showTab()
    } catch (e: Throwable) { say("Sticker impossible : ${e.message ?: e.javaClass.simpleName}") }

    // ---------- images récentes ----------
    // shortcut: les récentes sont enregistrées en JPEG, la transparence d'un PNG est perdue ; à changer en PNG si ça gêne.

    private fun galleryDir() = File(filesDir, "gallery").apply { mkdirs() }
    private fun recents() = (galleryDir().listFiles()?.sortedDescending() ?: emptyList())

    private fun saveRecent(b: Bitmap) {
        File(galleryDir(), "%020d.jpg".format(System.currentTimeMillis())).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        recents().drop(30).forEach { it.delete() }
    }

    private fun gallery() {
        val files = recents()
        if (files.isEmpty()) { say("Aucune image récente"); return }
        val grid = GridLayout(this).apply { columnCount = 3; setPadding(dp(8), dp(8), dp(8), dp(8)) }
        val dlg = AlertDialog.Builder(this).setTitle("Images récentes").setView(ScrollView(this).apply { addView(grid) }).setNegativeButton("Fermer", null).create()
        for (f in files) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
            var s = 1; while (max(o.outWidth, o.outHeight) / s > 220) s *= 2
            val t = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: continue
            grid.addView(ImageView(this).apply {
                setImageBitmap(t); scaleType = ImageView.ScaleType.CENTER_CROP
                setOnClickListener { BitmapFactory.decodeFile(f.path)?.let { b -> setBackground(b, false) }; dlg.dismiss() }
            }, GridLayout.LayoutParams().apply { width = dp(96); height = dp(96); setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        dlg.show()
    }

    // ---------- export ----------

    private fun exportDialog() {
        var fmt = 0; var big = false
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        fun group(items: List<String>, set: (Int) -> Unit) = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            items.forEachIndexed { i, n -> addView(RadioButton(this@MainActivity).apply { text = n; id = i + 1 }) }
            check(1); setOnCheckedChangeListener { _, id -> set(id - 1) }
        }
        box.addView(TextView(this).apply { text = "Format" }); box.addView(group(listOf("PNG", "JPG", "WebP")) { fmt = it })
        box.addView(TextView(this).apply { text = "Taille"; setPadding(0, dp(8), 0, 0) }); box.addView(group(listOf("Normale", "Grande (×2)")) { big = it == 1 })
        AlertDialog.Builder(this).setTitle("Exporter").setView(box)
            .setPositiveButton("Enregistrer") { _, _ -> export(fmt, big, false) }
            .setNeutralButton("Partager") { _, _ -> export(fmt, big, true) }
            .setNegativeButton("Annuler", null).show()
    }

    @Suppress("DEPRECATION")
    private fun export(fmt: Int, big: Boolean, share: Boolean) {
        val m = Meme(meme.image).also { it.filters = meme.filters; it.side = meme.side; it.bandFrac = meme.bandFrac; it.boxes += meme.boxes.map { b -> b.copy() }; it.stickers += meme.stickers.map { s -> s.copy() } }
        val bg = ed.bg
        say("Export…")
        thread {
            try {
                val g = canvasGeometry(m.image.width, m.image.height, m.side, m.bandFrac)
                val k = min(if (big) 2f else 1f, 4096f / max(g[0], g[1])) // plafond 4096 px pour la mémoire
                val out = Render.render(m, bg, k)
                val (mime, ext, cf) = when (fmt) {
                    1 -> Triple("image/jpeg", "jpg", Bitmap.CompressFormat.JPEG)
                    2 -> Triple("image/webp", "webp", if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP)
                    else -> Triple("image/png", "png", Bitmap.CompressFormat.PNG)
                }
                val v = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "Memegen_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + "." + ext)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Memegen"); put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = requireNotNull(contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)) { "MediaStore a refusé la création du fichier" }
                try {
                    contentResolver.openOutputStream(uri)!!.use { check(out.compress(cf, 92, it)) { "compression impossible" } }
                    contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                } catch (e: Throwable) { contentResolver.delete(uri, null, null); throw e }
                say("Enregistré dans Pictures/Memegen (${out.width}×${out.height})")
                if (share) runOnUiThread {
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                }
            } catch (e: Throwable) { say("Export impossible : ${e.message ?: e.javaClass.simpleName}") }
        }
    }
}
