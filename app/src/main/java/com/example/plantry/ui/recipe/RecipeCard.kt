package com.example.plantry.ui.recipe

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.plantry.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What the shared recipe card shows; amounts are those of the recipe's own [servings]. */
data class RecipeCardContent(
    val title: String,
    val servings: Int,
    val totalMinutes: Int?,
    val activeMinutes: Int?,
    val lines: List<String>,
    val steps: List<String>,
    /** The first photo, a JPEG; null without photos. */
    val photo: ByteArray?,
)

private const val CARD_WIDTH = 1080
private const val MARGIN = 64
private const val MAX_PHOTO_ASPECT = 3f / 4f // height / width

/**
 * Draws the recipe as one tall light card, whatever theme the app is in: the photo on top, then the
 * title, the portions and times, the Zutaten and the numbered Zubereitung. A section without content
 * is left out. [accent] colours the headings and step numbers.
 */
fun renderRecipeCard(context: Context, content: RecipeCardContent, accent: Int): Bitmap {
    val inner = CARD_WIDTH - 2 * MARGIN
    val ink = Color.rgb(0x1C, 0x1B, 0x1F)
    val muted = Color.rgb(0x49, 0x45, 0x4F)
    fun paint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    fun layout(text: String, paint: TextPaint, width: Int = inner) =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .build()

    val photo = content.photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    val photoHeight = photo?.let { (CARD_WIDTH * minOf(it.height.toFloat() / it.width, MAX_PHOTO_ASPECT)).toInt() } ?: 0

    val title = layout(content.title, paint(64f, ink, bold = true))
    val minutes = { m: Int -> context.getString(R.string.recipe_minutes, m) }
    val meta = listOfNotNull(
        context.resources.getQuantityString(R.plurals.recipe_servings_count, content.servings, content.servings),
        content.totalMinutes?.let { context.getString(R.string.share_time_total, minutes(it)) },
        content.activeMinutes?.let { context.getString(R.string.share_time_active, minutes(it)) },
    ).joinToString("  ·  ")
    val metaLayout = layout(meta, paint(38f, muted))

    val headingPaint = paint(46f, accent, bold = true)
    val bodyPaint = paint(40f, ink)
    val numberPaint = paint(40f, accent, bold = true)
    val numberWidth = 72

    val ingredientHeading = context.getString(R.string.recipe_section_lines).takeIf { content.lines.isNotEmpty() }
    val stepHeading = context.getString(R.string.recipe_section_steps).takeIf { content.steps.isNotEmpty() }
    val lineLayouts = content.lines.map { layout("•  $it", bodyPaint) }
    val stepLayouts = content.steps.map { layout(it, bodyPaint, inner - numberWidth) }

    val gap = 16
    val sectionGap = 56
    var height = photoHeight + MARGIN + title.height + 12 + metaLayout.height
    if (ingredientHeading != null) height += sectionGap + 46 + 24 + lineLayouts.sumOf { it.height + gap }
    if (stepHeading != null) height += sectionGap + 46 + 24 + stepLayouts.sumOf { it.height + gap * 2 }
    height += MARGIN

    val bitmap = Bitmap.createBitmap(CARD_WIDTH, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    if (photo != null) {
        val scale = maxOf(CARD_WIDTH.toFloat() / photo.width, photoHeight.toFloat() / photo.height)
        val srcW = (CARD_WIDTH / scale).toInt()
        val srcH = (photoHeight / scale).toInt()
        val left = (photo.width - srcW) / 2
        val top = (photo.height - srcH) / 2
        canvas.drawBitmap(photo, Rect(left, top, left + srcW, top + srcH), Rect(0, 0, CARD_WIDTH, photoHeight), Paint(Paint.FILTER_BITMAP_FLAG))
        photo.recycle()
    }
    var y = photoHeight + MARGIN
    fun draw(l: StaticLayout, x: Int = MARGIN) {
        canvas.save()
        canvas.translate(x.toFloat(), y.toFloat())
        l.draw(canvas)
        canvas.restore()
        y += l.height
    }
    fun drawHeading(text: String) {
        y += sectionGap
        draw(layout(text, headingPaint))
        y += 12
        canvas.drawRect(MARGIN.toFloat(), y.toFloat(), (CARD_WIDTH - MARGIN).toFloat(), y + 3f, Paint().apply { color = accent })
        y += 12
    }
    draw(title)
    y += 12
    draw(metaLayout)
    if (ingredientHeading != null) {
        drawHeading(ingredientHeading)
        lineLayouts.forEach { draw(it); y += gap }
    }
    if (stepHeading != null) {
        drawHeading(stepHeading)
        stepLayouts.forEachIndexed { index, step ->
            canvas.drawText("${index + 1}.", MARGIN.toFloat(), y + numberPaint.textSize, numberPaint)
            draw(step, MARGIN + numberWidth)
            y += gap * 2
        }
    }
    return bitmap
}

/** Renders the card, writes it as a PNG named after the recipe and opens the share sheet for it, with the title as text. */
suspend fun shareRecipeCard(context: Context, content: RecipeCardContent, accent: Int) {
    val uri = withContext(Dispatchers.Default) {
        val bitmap = renderRecipeCard(context, content, accent)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val name = content.title.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').ifEmpty { "Rezept" }.take(60)
        val file = File(dir, "$name.png")
        withContext(Dispatchers.IO) { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        bitmap.recycle()
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, content.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}
