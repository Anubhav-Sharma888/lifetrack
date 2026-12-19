package com.lifetrack.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Renders 100% offline OLED Liquid Glass summary & 3D trophy cards (1080 × 1350 PNG) onto an
 * Android Bitmap via hardware-agnostic Canvas drawing — zero telemetry, zero cloud servers.
 */
object ShareCardExporter {
    const val CARD_WIDTH = 1080
    const val CARD_HEIGHT = 1350

    fun renderWrappedCard(
        title: String,
        periodLabel: String,
        completionPercent: Int?,
        bestStreakDays: Int,
        studyHoursLabel: String,
        milestonesEarnedLabel: String,
        heatmapLevels28d: List<Int>
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawLiquidBackground(canvas, primaryGlow = Color.rgb(16, 185, 129), secondaryGlow = Color.rgb(59, 130, 246))

        // Header eyebrow
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(52, 211, 153)
            textSize = 30f
            letterSpacing = 0.16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("LIFETRACK · OFFLINE WRAPPED", 86f, 120f, labelPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 66f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(title.take(26), 86f, 204f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 34f
        }
        canvas.drawText(periodLabel, 86f, 258f, subPaint)

        // Glowing completion ring
        val cx = CARD_WIDTH / 2f
        val cy = 530f
        val r = 175f
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 34f
        }
        canvas.drawCircle(cx, cy, r, trackPaint)

        val pct = (completionPercent ?: 0).coerceIn(0, 100)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 34f
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                intArrayOf(Color.rgb(52, 211, 153), Color.rgb(96, 165, 250), Color.rgb(167, 139, 250)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(oval, -90f, 360f * (pct / 100f), false, arcPaint)

        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 86f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(if (completionPercent == null) "—" else "$pct%", cx, cy + 28f, pctPaint)
        val ringSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("COMPLETION RATE", cx, cy + 72f, ringSubPaint)

        // Stat glass row
        drawGlassTile(canvas, RectF(86f, 780f, 386f, 945f), "BEST STREAK", "${bestStreakDays}d", Color.rgb(251, 191, 36))
        drawGlassTile(canvas, RectF(412f, 780f, 668f, 945f), "STUDY TIME", studyHoursLabel, Color.rgb(96, 165, 250))
        drawGlassTile(canvas, RectF(694f, 780f, 994f, 945f), "TROPHIES", milestonesEarnedLabel, Color.rgb(167, 139, 250))

        // 28-day heatmap glass card
        val heatRect = RectF(86f, 990f, 994f, 1215f)
        drawGlassBox(canvas, heatRect)
        val heatTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            textSize = 24f
            letterSpacing = 0.1f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("LAST 28 DAYS CONSISTENCY", 122f, 1044f, heatTitle)
        val cells = if (heatmapLevels28d.size >= 28) heatmapLevels28d.takeLast(28)
        else List(28 - heatmapLevels28d.size) { 0 } + heatmapLevels28d
        val cols = 14
        val gap = 14f
        val cellSize = ((heatRect.width() - 72f - (cols - 1) * gap) / cols).coerceAtLeast(18f)
        val startX = 122f
        val startY = 1072f
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 28) {
            val row = i / cols
            val col = i % cols
            val level = cells[i].coerceIn(0, 4)
            cellPaint.color = when (level) {
                1 -> Color.rgb(6, 78, 59)
                2 -> Color.rgb(4, 120, 87)
                3 -> Color.rgb(16, 185, 129)
                4 -> Color.rgb(52, 211, 153)
                else -> Color.rgb(30, 41, 59)
            }
            val left = startX + col * (cellSize + gap)
            val top = startY + row * (cellSize + gap)
            canvas.drawRoundRect(RectF(left, top, left + cellSize, top + cellSize), 10f, 10f, cellPaint)
        }

        drawFooter(canvas)
        return bitmap
    }

    fun renderTrophyCard(
        trophyTitle: String,
        trophySubtitle: String,
        categoryLabel: String,
        earnedDateText: String
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawLiquidBackground(canvas, primaryGlow = Color.rgb(251, 191, 36), secondaryGlow = Color.rgb(139, 92, 246))

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(251, 191, 36)
            textSize = 30f
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("MILESTONE UNLOCKED", CARD_WIDTH / 2f, 180f, labelPaint)

        // 3D studio-lit golden orb
        val cx = CARD_WIDTH / 2f
        val cy = 540f
        val orbRadius = 210f
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, orbRadius * 1.65f,
                intArrayOf(Color.argb(110, 251, 191, 36), Color.TRANSPARENT),
                floatArrayOf(0.2f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, orbRadius * 1.65f, haloPaint)

        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - orbRadius * 0.34f, cy - orbRadius * 0.34f, orbRadius * 1.38f,
                intArrayOf(Color.rgb(254, 243, 199), Color.rgb(245, 158, 11), Color.rgb(120, 53, 15)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, orbRadius, orbPaint)

        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 150f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("★", cx, cy + 54f, starPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(trophyTitle.take(26), cx, 900f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(trophySubtitle.take(44), cx, 970f, subPaint)

        drawGlassTile(canvas, RectF(220f, 1045f, 860f, 1190f), categoryLabel.uppercase(), earnedDateText, Color.rgb(52, 211, 153))
        drawFooter(canvas)
        return bitmap
    }

    fun shareBitmap(context: Context, bitmap: Bitmap, fileName: String, shareTitle: String): Boolean = runCatching {
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(dir, "$safeName.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, shareTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    private fun drawLiquidBackground(canvas: Canvas, primaryGlow: Int, secondaryGlow: Int) {
        canvas.drawColor(Color.rgb(6, 9, 15))
        val orb1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                180f, 180f, 680f,
                intArrayOf(Color.argb(90, Color.red(primaryGlow), Color.green(primaryGlow), Color.blue(primaryGlow)), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(180f, 180f, 680f, orb1)

        val orb2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                920f, 920f, 640f,
                intArrayOf(Color.argb(75, Color.red(secondaryGlow), Color.green(secondaryGlow), Color.blue(secondaryGlow)), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(920f, 920f, 640f, orb2)
    }

    private fun drawGlassBox(canvas: Canvas, rect: RectF) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 18, 25, 38)
        }
        canvas.drawRoundRect(rect, 34f, 34f, fill)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(Color.argb(110, 255, 255, 255), Color.argb(24, 255, 255, 255)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, 34f, 34f, rim)
    }

    private fun drawGlassTile(canvas: Canvas, rect: RectF, label: String, value: String, accent: Int) {
        drawGlassBox(canvas, rect)
        val lPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 21f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val cx = rect.centerX()
        canvas.drawText(label, cx, rect.top + 54f, lPaint)
        canvas.drawText(value.take(14), cx, rect.top + 118f, vPaint)
    }

    private fun drawFooter(canvas: Canvas) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("100% offline · Generated on-device with LifeTrack 3.0", CARD_WIDTH / 2f, 1290f, footerPaint)
    }
}
