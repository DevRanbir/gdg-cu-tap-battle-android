package org.gdgcu.tapbattle.ui

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.gdgcu.tapbattle.BuildConfig
import org.gdgcu.tapbattle.R
import org.gdgcu.tapbattle.game.Standing
import org.gdgcu.tapbattle.game.ordinal
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One player's result as a 4:3 event ticket: name and rivals on the ticket, place and score on the stub. */
class ResultPoster(private val context: Context) {
    private val wide = font(R.font.anybody_wide_black)
    private val medium = font(R.font.anybody_medium_black)
    private val strong = font(R.font.anybody_strong)
    private val red = Color.rgb(225, 6, 0)

    private fun font(id: Int): Typeface = checkNotNull(ResourcesCompat.getFont(context, id))

    fun draw(standings: List<Standing>, you: Standing, date: LocalDate = LocalDate.now()): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val ticket = Path().apply { addRoundRect(RectF(EDGE, EDGE, WIDTH - EDGE, HEIGHT - EDGE), 48f, 48f, Path.Direction.CW) }
        canvas.drawPath(ticket, fill(Color.WHITE))
        canvas.save()
        canvas.clipPath(Path().apply { addRect(TEAR, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), Path.Direction.CW) })
        canvas.drawPath(ticket, fill(red))
        canvas.restore()
        val black = fill(Color.BLACK)
        for (i in 0 until 19) canvas.drawRoundRect(RectF(TEAR - 4f, 130f + i * 44f, TEAR + 4f, 152f + i * 44f), 4f, 4f, black)
        canvas.drawCircle(TEAR, EDGE, 44f, black)
        canvas.drawCircle(TEAR, HEIGHT - EDGE, 44f, black)

        body(canvas, standings, you)
        stub(canvas, standings, you, date)
        return bitmap
    }

    private fun body(canvas: Canvas, standings: List<Standing>, you: Standing) {
        val width = BODY_END - LEFT
        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.gdg_logo)
        canvas.drawBitmap(logo, null, RectF(LEFT, 116f, LEFT + 170f, 116f + 170f * logo.height / logo.width), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        canvas.text("GDG Tap Battle", LEFT + 200f, 181f, 50f, medium, Color.BLACK, width - 200f)

        // One word a line; both lines shrink together when either is too long.
        val name = you.name.split(" ", limit = 2)
        val measure = Paint().apply { typeface = medium; textSize = 130f }
        val size = minOf(130f, 130f * width / name.maxOf(measure::measureText))
        name.forEachIndexed { i, word -> canvas.text(word, LEFT, 410f + i * 140f, size, medium, Color.BLACK, width) }

        val others = standings.filter { it.playerId != you.playerId }.take(3)
        others.forEachIndexed { i, standing ->
            val base = 666f + i * 58f
            canvas.text(ordinal(standing.rank), LEFT, base, 38f, medium, Color.BLACK, 96f)
            canvas.text(standing.name, LEFT + 112f, base, 36f, strong, Color.BLACK, 480f)
            canvas.text(standing.score.toString(), BODY_END, base, 40f, medium, Color.BLACK, 130f, Paint.Align.RIGHT)
        }
        if (others.isEmpty()) canvas.text("I won the round.", LEFT, 702f, 60f, medium, red, width)

        canvas.drawRect(LEFT, 838f, BODY_END, 842f, fill(Color.BLACK))
        canvas.text("Workshop by Ranbir Khurana", LEFT, 906f, 40f, medium, Color.BLACK, width)
        canvas.text("Android Lead, GDGoC CU", LEFT, 954f, 32f, strong, Color.BLACK, width)
    }

    private fun stub(canvas: Canvas, standings: List<Standing>, you: Standing, date: LocalDate) {
        val centre = (TEAR + WIDTH - EDGE) / 2
        fun line(text: String, y: Float, size: Float, face: Typeface) =
            canvas.text(text, centre, y, size, face, Color.WHITE, 360f, Paint.Align.CENTER)
        if (standings.count { it.rank == you.rank } > 1) line("Tied for", 246f, 44f, medium)
        line(ordinal(you.rank), 408f, 200f, wide)
        line(if (standings.size > 1) "of ${standings.size} players" else "place", 488f, 44f, medium)
        line(you.score.toString(), 746f, 170f, medium)
        line(if (you.score == 1) "point" else "points", 826f, 44f, medium)
        line(date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), 954f, 36f, strong)
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Shrinks to fit [maxWidth], so "112th" or a long name never runs off the poster. */
    private fun Canvas.text(text: String, x: Float, y: Float, size: Float, face: Typeface, ink: Int, maxWidth: Float, align: Paint.Align = Paint.Align.LEFT) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; color = ink; textAlign = align }
        val width = paint.measureText(text)
        if (width > maxWidth) paint.textSize = size * maxWidth / width
        drawText(text, x, y, paint)
    }

    companion object {
        const val WIDTH = 1440
        const val HEIGHT = 1080
        private const val EDGE = 56f
        /** Where the stub would tear off. */
        private const val TEAR = 940f
        private const val LEFT = 112f
        private const val BODY_END = 850f

        /** Older versions would need a storage permission; there, sharing covers saving too. */
        val canSave = Build.VERSION.SDK_INT >= 29
    }
}

/** Opens Android's share sheet with the poster attached. */
suspend fun sharePoster(context: Context, standings: List<Standing>, you: Standing) {
    val uri = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "posters").apply { mkdirs() }
        val file = File(folder, "tap-battle-result.png")
        file.outputStream().use { ResultPoster(context).draw(standings, you).compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.share", file)
    }
    val points = if (you.score == 1) "1 point" else "${you.score} points"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        val won = you.rank == 1 && standings.count { it.rank == 1 } == 1
        putExtra(Intent.EXTRA_TEXT, (if (won) "I won GDG Tap Battle" else "I came ${ordinal(you.rank)} in GDG Tap Battle") + " with $points.")
        clipData = ClipData.newRawUri("GDG Tap Battle result", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share your result"))
}

/** Saves the poster to Pictures/GDG Tap Battle, where gallery apps find it. Needs [ResultPoster.canSave]. */
suspend fun savePoster(context: Context, standings: List<Standing>, you: Standing): Uri = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < 29) throw IOException("Saving needs Android 10")
    val resolver = context.contentResolver
    val details = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "tap-battle-${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GDG Tap Battle")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, details) ?: throw IOException("No storage")
    try {
        val out = resolver.openOutputStream(uri) ?: throw IOException("No storage")
        out.use { ResultPoster(context).draw(standings, you).compress(Bitmap.CompressFormat.PNG, 100, it) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    } catch (e: IOException) {
        resolver.delete(uri, null, null) // Leave no half-written picture behind.
        throw e
    }
    uri
}
