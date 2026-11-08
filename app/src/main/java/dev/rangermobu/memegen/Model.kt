package dev.rangermobu.memegen

import android.graphics.Bitmap

val FONTS = listOf("Anton (Impact)", "Sans gras", "Serif gras", "Mono gras")

/** Coordonnées en fractions du canvas final (bandeau inclus). [size] = taille MAX de police (fraction de la hauteur). */
class TextBox(
    var text: String = "", var x: Float = 0.5f, var y: Float = 0.5f, var size: Float = 0.12f, var w: Float = 0.9f, var h: Float = 0.2f,
    var color: Int = 0xFFFFFFFF.toInt(), var outlineColor: Int = 0xFF000000.toInt(), var outline: Float = 0.08f,
    var uppercase: Boolean = true, var font: Int = 0, var hidden: Boolean = false, var locked: Boolean = false,
) {
    fun copy() = TextBox(text, x, y, size, w, h, color, outlineColor, outline, uppercase, font, hidden, locked)
}

/** Image posée sur le fond, sous les textes ; la hauteur suit le ratio de l'image. */
class Sticker(val image: Bitmap, var x: Float = 0.5f, var y: Float = 0.5f, var w: Float = 0.3f, var hidden: Boolean = false, var locked: Boolean = false) {
    fun copy() = Sticker(image, x, y, w, hidden, locked)
}

class Meme(var image: Bitmap) {
    var filters = Filters()
    var side = Side.None
    var bandFrac = 0.25f
    val boxes = ArrayList<TextBox>()
    val stickers = ArrayList<Sticker>()
    /** Zone de texte qui suit le bandeau. */
    var bandBox: Int? = null
}
