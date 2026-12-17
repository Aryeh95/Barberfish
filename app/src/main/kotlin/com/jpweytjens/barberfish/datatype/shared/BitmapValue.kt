package com.jpweytjens.barberfish.datatype.shared

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.collection.LruCache
import androidx.core.graphics.createBitmap
import io.hammerhead.karooext.models.ViewConfig
import kotlin.math.roundToInt

private const val MIN_BITMAP_HEIGHT_PX = 30
internal const val LETTER_SPACING = -0.04f

/** The paint value text is drawn with, so a width measured with it is the width drawn. */
internal fun valuePaint(fontSizePx: Float): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("relative", Typeface.NORMAL)
        textSize = fontSizePx
        letterSpacing = LETTER_SPACING
    }

/** The paint header labels are drawn with, so a width measured with it is the width drawn. */
internal fun headerPaint(fontSizePx: Float): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("ibm-plex-sans-condensed", Typeface.NORMAL)
        textSize = fontSizePx
    }

/**
 * Height in px a header label reserves for [maxLines] lines of [paint] at [lineSpacingMult]:
 * `lineH + (maxLines − 1) × round(lineH × mult)`, with `lineH` from `Paint.getFontMetricsInt`.
 * [renderHeaderBitmap] draws into exactly this height.
 */
internal fun headerReservedHeightPx(paint: Paint, maxLines: Int, lineSpacingMult: Float): Int {
    val fm = paint.fontMetricsInt
    val lineHeight = fm.descent - fm.ascent
    return lineHeight + (maxLines - 1) * (lineHeight * lineSpacingMult).roundToInt()
}

/**
 * Prefix glued to the climb value in the stacked Ride Remaining field; rendered as the ascent arrow
 * icon (see [renderStackedValueBitmap]).
 */
const val ASCENT_MARKER = "↗ "

/** Prefix glued to Ride Remaining's descent value; rendered as the descent arrow icon. */
const val DESCENT_MARKER = "↘ "

private val VALUE_MARKERS = listOf(ASCENT_MARKER, DESCENT_MARKER)

/** [text] without its leading marker glyph, which an icon replaces. */
internal fun stripValueMarker(text: String): String =
    VALUE_MARKERS.firstOrNull { text.startsWith(it) }?.let { text.removePrefix(it) } ?: text

// Bitmap height as a fraction of the value font base sp. Sized to the
// visible cap (~0.7 × textSize) plus a small buffer; tight enough to fit
// 5×1's baseline_box without ImageView fitCenter downscaling.
internal const val VALUE_BITMAP_HEIGHT_RATIO = 0.74f

/**
 * Constant bitmap height per layout: `VALUE_BITMAP_HEIGHT_RATIO × valueFontBaseSp × density`.
 *
 * Independent of `fontSizeForCell` shrinks so the baseline stays stable across content-driven font
 * changes.
 */
fun valueBitmapHeightPx(valueFontBaseSp: Int, density: Float): Int {
    val raw = (VALUE_BITMAP_HEIGHT_RATIO * valueFontBaseSp * density).toInt()
    return raw.coerceAtLeast(MIN_BITMAP_HEIGHT_PX)
}

// Fraction of a row's band the digits fill, leaving a small vertical margin so the top row
// doesn't clip against the bitmap's top edge and the rows stay readable.
private const val TWO_ROW_DIGIT_FILL = 0.95f

/**
 * Render stacked value [rows] into a full-cell-width `ARGB_8888` bitmap. The rows share the
 * standard single-row value height ([bitmapHeightPx]) split into equal bands, so the stacked field
 * keeps the same value footprint as the single-row fields. Each row is aligned to the field edge
 * per [alignment] (matching the single-row fields) and vertically centered in its band. The font is
 * sized so a digit fills [TWO_ROW_DIGIT_FILL] of a band, then shrunk to fit the cell width.
 *
 * Each row may carry a leading icon ([icons], pre-tinted, by row) drawn inline before its number as
 * [icon][gap][number] — e.g. the route glyph before the distance and the ascent arrow before the
 * climb in Ride Remaining. A row whose text starts with a marker ([ASCENT_MARKER],
 * [DESCENT_MARKER]) has the glyph stripped (the icon replaces it); a row with an icon but no marker
 * keeps its full number. Rows without an icon draw their whole string aligned to the field edge.
 * Every row is expected to be non-empty.
 */
// Suppressed: like renderWindArrowValueBitmap and renderHeaderBitmap, one parameter per
// independent input; no grouping type would earn its keep.
@Suppress("LongParameterList")
fun renderStackedValueBitmap(
    rows: List<String>,
    bitmapHeightPx: Int,
    cellWidthPx: Float,
    color: Int,
    alignment: ViewConfig.Alignment,
    rowGapPx: Float = 4f,
    icons: List<Bitmap?> = emptyList(),
): Bitmap {
    val width = cellWidthPx.toInt().coerceAtLeast(1)
    val count = rows.size.coerceAtLeast(1)
    val bandPx = ((bitmapHeightPx - rowGapPx * (count - 1)) / count).coerceAtLeast(1f)

    fun paintAt(sizePx: Float) = valuePaint(sizePx).apply { this.color = color }

    val bounds = Rect()

    // A row with an icon is drawn as [icon][gap][number], the [marker] glyph stripped: the icon is
    // 1.3x the number's height and the gap 0.12x the font. Both the width fit and the drawing
    // read it from here, so the fit measures what is drawn.
    class RowUnit(val number: String, val iconPx: Float, val gapPx: Float, val numberPx: Float) {
        val widthPx = iconPx + gapPx + numberPx
    }
    fun rowUnit(text: String, p: Paint): RowUnit {
        val number = stripValueMarker(text)
        val numberBounds = Rect().also { p.getTextBounds(number, 0, number.length, it) }
        return RowUnit(
            number,
            numberBounds.height() * 1.3f,
            p.textSize * 0.12f,
            p.measureText(number),
        )
    }
    fun rowWidth(text: String, icon: Bitmap?, p: Paint): Float =
        if (icon == null) p.measureText(text) else rowUnit(text, p).widthPx

    // Height-fit: a digit fills most of one band (margin avoids top/bottom clipping).
    paintAt(100f).getTextBounds("0", 0, 1, bounds)
    var fontPx =
        if (bounds.height() > 0) 100f * (bandPx * TWO_ROW_DIGIT_FILL) / bounds.height() else bandPx
    // Width-fit: shrink so the widest row, as drawn, fits the cell. Icon and gap scale with the
    // font, so one factor fits the whole row.
    run {
        val p = paintAt(fontPx)
        val needed =
            rows.withIndex().maxOfOrNull { (i, row) -> rowWidth(row, icons.getOrNull(i), p) } ?: 0f
        if (needed > width) fontPx *= width / needed
    }
    val paint = paintAt(fontPx)
    val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }

    val bitmap = Bitmap.createBitmap(width, bitmapHeightPx, Bitmap.Config.ARGB_8888)
    bitmap.density = Bitmap.DENSITY_NONE
    val canvas = Canvas(bitmap)

    // Draw a row vertically centered within the band starting at [bandTop]. With an [icon] it is
    // drawn as [icon][gap][number] (a marker glyph stripped if present); otherwise the whole
    // string is drawn aligned to the field edge.
    fun drawRow(text: String, bandTop: Float, icon: Bitmap?) {
        val center = bandTop + bandPx / 2f
        if (icon == null) {
            paint.textAlign = alignment.paintAlign()
            paint.getTextBounds(text, 0, text.length, bounds)
            canvas.drawText(
                text,
                alignment.startX(width, 0f),
                center - (bounds.top + bounds.bottom) / 2f,
                paint,
            )
            return
        }
        paint.textAlign = Paint.Align.LEFT
        val unit = rowUnit(text, paint)
        paint.getTextBounds(unit.number, 0, unit.number.length, bounds)
        val unitLeft = alignment.startX(width, unit.widthPx)
        val iconTop = center - unit.iconPx / 2f
        canvas.drawBitmap(
            icon,
            null,
            RectF(unitLeft, iconTop, unitLeft + unit.iconPx, iconTop + unit.iconPx),
            iconPaint,
        )
        canvas.drawText(
            unit.number,
            unitLeft + unit.iconPx + unit.gapPx,
            center - (bounds.top + bounds.bottom) / 2f,
            paint,
        )
    }
    rows.forEachIndexed { i, row -> drawRow(row, i * (bandPx + rowGapPx), icons.getOrNull(i)) }
    return bitmap
}

/** Paint alignment matching the field's [ViewConfig.Alignment]. */
private fun ViewConfig.Alignment.paintAlign(): Paint.Align =
    when (this) {
        ViewConfig.Alignment.LEFT -> Paint.Align.LEFT
        ViewConfig.Alignment.CENTER -> Paint.Align.CENTER
        ViewConfig.Alignment.RIGHT -> Paint.Align.RIGHT
    }

/**
 * Left edge of content [contentW] wide aligned in [width]. With a zero width it is the anchor a
 * [paintAlign]-aligned string is drawn at.
 */
private fun ViewConfig.Alignment.startX(width: Int, contentW: Float): Float =
    when (this) {
        ViewConfig.Alignment.LEFT -> 0f
        ViewConfig.Alignment.CENTER -> (width - contentW) / 2f
        ViewConfig.Alignment.RIGHT -> width - contentW
    }

// Share of the value height a digit fills when values sit side by side, as tall as the single
// value they replace.
private const val SIDE_BY_SIDE_DIGIT_FILL = 0.92f

// Gap between side-by-side values, and between an icon and its number, in ems.
private const val SIDE_BY_SIDE_GAP_EM = 0.45f
private const val SIDE_BY_SIDE_ICON_GAP_EM = 0.12f

/** Values drawn side by side, each with an optional pre-tinted leading icon ([icons], by value). */
data class SideBySideValues(val values: List<String>, val icons: List<Bitmap?> = emptyList())

/**
 * Render values side by side into one value-height bitmap, the horizontal counterpart of
 * [renderStackedValueBitmap]: each as [icon][gap][number] (a marker glyph stripped, the icon
 * replacing it), the row aligned to the field edge per [alignment] and vertically centred. The font
 * fills the height like a single value and shrinks so the row fits [cellWidthPx].
 */
fun renderSideBySideValueBitmap(
    values: SideBySideValues,
    bitmapHeightPx: Int,
    cellWidthPx: Float,
    color: Int,
    alignment: ViewConfig.Alignment,
): Bitmap {
    val width = cellWidthPx.toInt().coerceAtLeast(1)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("relative", Typeface.NORMAL)
            this.color = color
            letterSpacing = LETTER_SPACING
            textAlign = Paint.Align.LEFT
            textSize = 100f
        }
    val zero = Rect()
    paint.getTextBounds("0", 0, 1, zero)
    paint.textSize =
        if (zero.height() > 0) 100f * bitmapHeightPx * SIDE_BY_SIDE_DIGIT_FILL / zero.height()
        else bitmapHeightPx.toFloat()
    val numbers = values.values.map(::stripValueMarker)
    val icons = numbers.indices.map { values.icons.getOrNull(it) }
    fun totalWidth(): Float {
        paint.getTextBounds("0", 0, 1, zero)
        val icon = zero.height() * 1.1f
        val units =
            numbers.indices.sumOf { i ->
                val iconW =
                    if (icons[i] != null) icon + paint.textSize * SIDE_BY_SIDE_ICON_GAP_EM else 0f
                (iconW + paint.measureText(numbers[i])).toDouble()
            }
        val gaps = (numbers.size - 1).coerceAtLeast(0)
        return units.toFloat() + paint.textSize * SIDE_BY_SIDE_GAP_EM * gaps
    }
    val needed = totalWidth()
    if (needed > width) paint.textSize *= width / needed
    paint.getTextBounds("0", 0, 1, zero)
    val iconSize = zero.height() * 1.1f
    val centre = bitmapHeightPx / 2f
    val baseline = centre - (zero.top + zero.bottom) / 2f
    var x = alignment.startX(width, totalWidth())
    val bitmap = createBitmap(width, bitmapHeightPx)
    bitmap.density = Bitmap.DENSITY_NONE
    val canvas = Canvas(bitmap)
    val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    numbers.forEachIndexed { i, number ->
        icons[i]?.let { icon ->
            val top = centre - iconSize / 2f
            canvas.drawBitmap(icon, null, RectF(x, top, x + iconSize, top + iconSize), iconPaint)
            x += iconSize + paint.textSize * SIDE_BY_SIDE_ICON_GAP_EM
        }
        canvas.drawText(number, x, baseline, paint)
        x += paint.measureText(number) + paint.textSize * SIDE_BY_SIDE_GAP_EM
    }
    return bitmap
}

/**
 * Render `text` into an `ARGB_8888` bitmap with the baseline pinned to the bitmap's bottom edge
 * (`bounds.bottom` ≈ 0 for digits).
 *
 * `bitmap.density = Bitmap.DENSITY_NONE` so RemoteViews renders at native pixel size with no
 * scaling. Width is clamped to `cellWidthPx`.
 */
fun renderValueBitmap(
    text: String,
    fontSizePx: Float,
    bitmapHeightPx: Int,
    cellWidthPx: Float,
    color: Int,
    alignment: ViewConfig.Alignment,
): Bitmap {
    val paint =
        valuePaint(fontSizePx).apply {
            this.color = color
            textAlign =
                when (alignment) {
                    ViewConfig.Alignment.LEFT -> Paint.Align.LEFT
                    ViewConfig.Alignment.CENTER -> Paint.Align.CENTER
                    ViewConfig.Alignment.RIGHT -> Paint.Align.RIGHT
                }
        }
    val measuredWidth = paint.measureText(text)
    val cellW = cellWidthPx.toInt().coerceAtLeast(1)
    val width = measuredWidth.toInt().coerceIn(1, cellW)

    val bounds = Rect()
    paint.getTextBounds(text, 0, text.length, bounds)
    val baselineY = (bitmapHeightPx - bounds.bottom).toFloat()

    val bitmap = Bitmap.createBitmap(width, bitmapHeightPx, Bitmap.Config.ARGB_8888)
    bitmap.density = Bitmap.DENSITY_NONE
    val canvas = Canvas(bitmap)

    val xPos =
        when (alignment) {
            ViewConfig.Alignment.LEFT -> 0f
            ViewConfig.Alignment.CENTER -> width / 2f
            ViewConfig.Alignment.RIGHT -> width.toFloat()
        }
    canvas.drawText(text, xPos, baselineY, paint)
    return bitmap
}

/**
 * Everything a header bitmap is drawn from. [renderHeaderBitmap] reads nothing else, so the spec is
 * also a complete cache key for [headerBitmap].
 */
data class HeaderSpec(
    val text: String,
    val fontSizePx: Float,
    val maxLines: Int,
    val availableWidthPx: Int,
    val color: Int,
    val alignment: ViewConfig.Alignment,
    val lineSpacingMult: Float,
    val translationYPx: Int = 0,
)

// A header is the same on every update of a field, so it is drawn once per spec. Sized for every
// header on screen at once (fields, HUD slots, config previews); an entry is one cell-wide bitmap,
// about 20-40 KB. Cached bitmaps are shared: never draw into or recycle one.
private const val HEADER_CACHE_ENTRIES = 48
private val headerBitmaps = LruCache<HeaderSpec, Bitmap>(HEADER_CACHE_ENTRIES)

/** The header bitmap for [spec], drawn on first use and shared after. */
fun headerBitmap(spec: HeaderSpec): Bitmap =
    headerBitmaps[spec] ?: renderHeaderBitmap(spec).also { headerBitmaps.put(spec, it) }

/**
 * Render an all-caps header [text] into an `ARGB_8888` bitmap that reproduces the native header:
 * `lines=[maxLines]`, font padding off, per-layout [lineSpacingMult] (0.6 in 2-col 5-row cells, 0.7
 * elsewhere). The reservation is the TextView height `lineH + (maxLines − 1) × round(lineH × mult)`
 * with `lineH` from `Paint.getFontMetricsInt`; shorter text centers in it (gravity center_vertical)
 * and [translationYPx] shifts the block (−3 px at 5-row Large). `density = DENSITY_NONE` so
 * RemoteViews renders 1:1.
 */
private fun renderHeaderBitmap(spec: HeaderSpec): Bitmap {
    val text = spec.text
    val fontSizePx = spec.fontSizePx
    val maxLines = spec.maxLines
    val availableWidthPx = spec.availableWidthPx
    val color = spec.color
    val alignment = spec.alignment
    val lineSpacingMult = spec.lineSpacingMult
    val translationYPx = spec.translationYPx
    val paint = headerPaint(fontSizePx).apply { this.color = color }
    val width = availableWidthPx.coerceAtLeast(1)
    val upper = text.uppercase()
    val align =
        when (alignment) {
            ViewConfig.Alignment.LEFT -> Layout.Alignment.ALIGN_NORMAL
            ViewConfig.Alignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            ViewConfig.Alignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

    val layout =
        StaticLayout.Builder.obtain(upper, 0, upper.length, paint, width)
            .setAlignment(align)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    val reservedHeight = headerReservedHeightPx(paint, maxLines, lineSpacingMult)
    val bitmapHeight = maxOf(reservedHeight, layout.height).coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(width, bitmapHeight, Bitmap.Config.ARGB_8888)
    bitmap.density = Bitmap.DENSITY_NONE
    val canvas = Canvas(bitmap)
    // A negative translation may clip the top of the first line's ascent area;
    // native clips identically at the cell edge and cap tops sit well below it.
    val centerOffset = ((reservedHeight - layout.height) / 2f).coerceAtLeast(0f)
    canvas.translate(0f, centerOffset + translationYPx)
    layout.draw(canvas)
    return bitmap
}
