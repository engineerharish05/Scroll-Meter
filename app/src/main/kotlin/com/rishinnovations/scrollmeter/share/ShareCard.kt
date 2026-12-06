package com.rishinnovations.scrollmeter.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.rishinnovations.scrollmeter.R
import java.io.File
import java.io.OutputStream

data class CardContent(val heading: String, val big: String, val lines: List<String>, val color: Long)

object ShareCard {
    private const val W = 1080
    private const val H = 1350
    private const val INK = 0xFF010100.toInt()

    val apps = listOf(
        "WhatsApp" to "com.whatsapp",
        "Instagram" to "com.instagram.android",
        "Facebook" to "com.facebook.katana",
        "X" to "com.twitter.android",
        "Telegram" to "org.telegram.messenger",
        "Snapchat" to "com.snapchat.android",
    )

    private fun draw(context: Context, content: CardContent): Bitmap {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFFF5EFDF.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun box(rect: RectF, color: Int) {
            paint.style = Paint.Style.FILL
            paint.color = INK
            canvas.drawRoundRect(RectF(rect).apply { offset(18f, 18f) }, 32f, 32f, paint)
            paint.color = color
            canvas.drawRoundRect(rect, 32f, 32f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 10f
            paint.color = INK
            canvas.drawRoundRect(rect, 32f, 32f, paint)
            paint.style = Paint.Style.FILL
        }
        fun text(value: String, y: Float, size: Float) {
            paint.color = INK
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = size
            val max = W - 220f
            val width = paint.measureText(value)
            if (width > max) paint.textSize = size * max / width
            canvas.drawText(value, W / 2f, y, paint)
        }
        box(RectF(60f, 60f, W - 78f, H - 78f), content.color.toInt())
        text(content.heading, 220f, 68f)
        text(content.big, 560f, 230f)
        content.lines.forEachIndexed { i, line -> text(line, 700f + i * 80f, 48f) }
        BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_foreground)?.let { logo ->
            canvas.drawBitmap(logo, null, RectF(W / 2f - 160f, 900f, W / 2f + 160f, 1220f), paint)
        }
        text("ScrollMeter", 1230f, 52f)
        return bitmap
    }

    private fun write(bitmap: Bitmap, png: Boolean, out: OutputStream) {
        bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, out)
    }

    private fun mime(png: Boolean) = if (png) "image/png" else "image/jpeg"
    private fun name(png: Boolean) = "scrollmeter-${System.currentTimeMillis()}.${if (png) "png" else "jpg"}"

    /** [targetPackage] null opens the system share sheet. Returns a message when something failed. */
    fun share(context: Context, content: CardContent, png: Boolean, targetPackage: String?): String? {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.delete() }
        val file = File(dir, name(png))
        file.outputStream().use { write(draw(context, content), png, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime(png))
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        return try {
            context.startActivity(
                if (targetPackage == null) Intent.createChooser(send, "Share card") else send.setPackage(targetPackage),
            )
            null
        } catch (_: ActivityNotFoundException) {
            "That app is not installed. Try More apps."
        } catch (_: SecurityException) {
            "That app would not accept the image. Try More apps."
        }
    }

    fun saveToPhone(context: Context, content: CardContent, png: Boolean): String {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name(png))
            put(MediaStore.Images.Media.MIME_TYPE, mime(png))
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ScrollMeter")
        }
        return runCatching {
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            resolver.openOutputStream(uri)!!.use { write(draw(context, content), png, it) }
            "Saved to Pictures/ScrollMeter"
        }.getOrDefault("Could not save the image")
    }
}
