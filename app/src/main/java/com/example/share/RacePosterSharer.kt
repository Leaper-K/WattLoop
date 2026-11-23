package com.example.share

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.PixelCopy
import androidx.core.content.FileProvider
import com.example.game.RaceCommentary
import com.example.game.RaceEngine
import com.example.game.RaceSnapshot
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

object RacePosterSharer {

    fun shareRacePoster(
        context: Context,
        snapshot: RaceSnapshot,
        playerNickname: String,
        playerFtpWatts: Int,
        isOnlineGroupRace: Boolean
    ) {
        val comment = RaceCommentary.generate(snapshot, playerFtpWatts, isOnlineGroupRace)
        val bitmap = renderPosterBitmap(snapshot, playerNickname, comment.headline, comment.quip)
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(sharedDir, "wattloop_race_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val timeText = RaceEngine.formatRaceTime(snapshot.player.finishTimeMs ?: snapshot.elapsedMs)
        val distKm = "%.2f km".format(snapshot.targetDistanceMeters / 1000f)
        val shareText = "${snapshot.circuit.lap.displayName} ($distKm) in $timeText • ${snapshot.avgPlayerWatts}W avg • P${snapshot.playerRank}/${snapshot.riders.size} on WattLoop — \"${comment.quip}\""

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText)
            putExtra(Intent.EXTRA_SUBJECT, "WattLoop Ride: ${snapshot.circuit.lap.displayName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Share Race Card to Strava / Friends")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun shareLeagueCsv(context: Context, leagueName: String, csvText: String) {
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val safeName = leagueName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "league" }
        val file = File(sharedDir, "${safeName}_standings.csv")
        file.writeText(csvText)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, csvText)
            putExtra(Intent.EXTRA_SUBJECT, "$leagueName Standings (Google Sheets CSV)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Export League to Google Sheets / CSV")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun renderPosterBitmap(
        snapshot: RaceSnapshot,
        playerNickname: String,
        headline: String,
        quip: String
    ): Bitmap {
        val width = 1080
        val height = 1350
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val inkNavy = 0xFF141821.toInt()
        val voltLime = 0xFFC8F526.toInt()
        val cobaltBlue = 0xFF166AFE.toInt()
        val coral = 0xFFFF5A36.toInt()
        val cardBg = 0xFF1D2331.toInt()
        val mutedText = 0xFF9AA8C4.toInt()

        canvas.drawColor(inkNavy)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Header badge
        paint.color = voltLime
        canvas.drawRoundRect(RectF(64f, 64f, 340f, 118f), 18f, 18f, paint)
        paint.color = inkNavy
        paint.textSize = 28f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("WATTLOOP v1.5", 86f, 100f, paint)

        // Title & rider
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = 56f
        canvas.drawText(snapshot.circuit.lap.displayName, 64f, 195f, paint)

        paint.color = mutedText
        paint.textSize = 32f
        paint.typeface = Typeface.DEFAULT
        val distKm = "%.2f km".format(snapshot.targetDistanceMeters / 1000f)
        canvas.drawText(
            "$playerNickname • ${snapshot.circuit.biome.displayName} • $distKm",
            64f,
            245f,
            paint
        )

        // Course Loop Card
        paint.color = cardBg
        val mapRect = RectF(64f, 290f, width - 64f, 710f)
        canvas.drawRoundRect(mapRect, 36f, 36f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = cobaltBlue
        canvas.drawRoundRect(mapRect, 36f, 36f, paint)
        paint.style = Paint.Style.FILL

        // Render circuit loop path inside mapRect
        val samples = snapshot.circuit.samples
        val minX = samples.minOf { it.xMeters }
        val maxX = samples.maxOf { it.xMeters }
        val minY = samples.minOf { it.yMeters }
        val maxY = samples.maxOf { it.yMeters }
        val spanX = (maxX - minX).coerceAtLeast(1f)
        val spanY = (maxY - minY).coerceAtLeast(1f)
        val innerPad = 56f
        val availW = mapRect.width() - innerPad * 2f
        val availH = mapRect.height() - innerPad * 2f
        val scale = minOf(availW / spanX, availH / spanY)
        val offX = mapRect.left + (mapRect.width() - spanX * scale) / 2f - minX * scale
        val offY = mapRect.top + (mapRect.height() - spanY * scale) / 2f - minY * scale

        val trackPath = Path().apply {
            samples.forEachIndexed { idx, s ->
                val x = s.xMeters * scale + offX
                val y = s.yMeters * scale + offY
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 24f
        paint.color = 0xFF0E131D.toInt()
        canvas.drawPath(trackPath, paint)
        paint.strokeWidth = 14f
        paint.color = voltLime
        canvas.drawPath(trackPath, paint)
        paint.style = Paint.Style.FILL

        // Start dot
        val start = samples.first()
        paint.color = coral
        canvas.drawCircle(start.xMeters * scale + offX, start.yMeters * scale + offY, 14f, paint)

        // Overall Stats Grid
        val finishTime = RaceEngine.formatRaceTime(snapshot.player.finishTimeMs ?: snapshot.elapsedMs)
        val stats = listOf(
            "FINISH" to finishTime,
            "RANK" to "P${snapshot.playerRank}/${snapshot.riders.size}",
            "AVG POWER" to "${snapshot.avgPlayerWatts} W",
            "AVG CADENCE" to "${snapshot.avgPlayerCadence} RPM",
            "TOP SPEED" to "%.1f KM/H".format(snapshot.maxPlayerSpeedKmh),
            "PEAK GRADE" to "${snapshot.circuit.maxGradePercent.roundToInt()}%"
        )

        val cellW = (width - 128f - 24f) / 3f
        val cellH = 148f
        stats.forEachIndexed { idx, (label, value) ->
            val col = idx % 3
            val row = idx / 3
            val left = 64f + col * (cellW + 12f)
            val top = 744f + row * (cellH + 14f)
            paint.color = cardBg
            canvas.drawRoundRect(RectF(left, top, left + cellW, top + cellH), 26f, 26f, paint)

            paint.color = mutedText
            paint.textSize = 24f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(label, left + 26f, top + 48f, paint)

            paint.color = if (idx == 0 || idx == 1) voltLime else 0xFFFFFFFF.toInt()
            paint.textSize = 42f
            canvas.drawText(value, left + 26f, top + 108f, paint)
        }

        // Sarcastic Commentary Card
        val quoteRect = RectF(64f, 1076f, width - 64f, 1286f)
        paint.color = 0xFF242B3D.toInt()
        canvas.drawRoundRect(quoteRect, 28f, 28f, paint)
        paint.color = coral
        paint.textSize = 28f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(headline.uppercase(), quoteRect.left + 32f, quoteRect.top + 52f, paint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8EEF9.toInt()
            textSize = 31f
        }
        val layout = StaticLayout.Builder
            .obtain(quip, 0, quip.length, textPaint, (quoteRect.width() - 64f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(quoteRect.left + 32f, quoteRect.top + 74f)
        layout.draw(canvas)
        canvas.restore()

        return bmp
    }

    /**
     * Captures a live screenshot of the current race screen and saves it directly
     * to the device gallery (Pictures/WattLoop) without interrupting the ride.
     */
    fun captureAndSaveRaceScreenshot(
        context: Context,
        onComplete: (success: Boolean, message: String) -> Unit
    ) {
        val activity = findActivity(context)
        if (activity == null) {
            onComplete(false, "Could not access screen for screenshot.")
            return
        }
        val window = activity.window
        val decorView = window.decorView
        val w = decorView.width
        val h = decorView.height
        if (w <= 0 || h <= 0) {
            onComplete(false, "Screen not ready for screenshot.")
            return
        }

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                PixelCopy.request(
                    window,
                    bitmap,
                    { copyResult ->
                        if (copyResult == PixelCopy.SUCCESS) {
                            saveBitmapToGallery(context, bitmap, onComplete)
                        } else {
                            onComplete(false, "Screenshot capture failed (code $copyResult).")
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } catch (e: Exception) {
                onComplete(false, "Screenshot failed: ${e.localizedMessage ?: "unknown error"}")
            }
        } else {
            try {
                val canvas = Canvas(bitmap)
                decorView.draw(canvas)
                saveBitmapToGallery(context, bitmap, onComplete)
            } catch (e: Exception) {
                onComplete(false, "Screenshot failed: ${e.localizedMessage ?: "unknown error"}")
            }
        }
    }

    private fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        onComplete: (Boolean, String) -> Unit
    ) {
        val filename = "WattLoop_${System.currentTimeMillis()}.png"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/WattLoop")
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: run {
                        onComplete(false, "Could not create gallery entry.")
                        return
                    }
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                onComplete(true, "📸 Screenshot saved to Pictures/WattLoop!")
            } else {
                val outDir = File(context.cacheDir, "shares").apply { mkdirs() }
                val outFile = File(outDir, filename)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                onComplete(true, "📸 Screenshot saved!")
            }
        } catch (e: Exception) {
            onComplete(false, "Could not save screenshot: ${e.localizedMessage ?: "error"}")
        } finally {
            bitmap.recycle()
        }
    }

    private fun findActivity(context: Context): Activity? {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}
