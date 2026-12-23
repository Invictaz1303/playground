package th.lotto.scan.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import th.lotto.core.OcrBlock
import th.lotto.core.OcrBox
import th.lotto.core.OcrLine

/**
 * [TextScanner] on the bundled ML Kit Latin recognizer. Everything runs on-device; images are never uploaded.
 *
 * [scan] does a single recognition pass (enough for one ticket held close to the camera).
 * [scanPanel] additionally recognises four overlapping, enlarged tiles and merges the results, so that the
 * small digits of far-away tickets on a vendor's panel are read too. Bounding boxes are always reported in
 * pixels of the bitmap that was passed in.
 *
 * Constructor is FINAL (AppContainer calls it).
 */
class MlKitTextScanner(private val context: Context) : TextScanner {

    private val recognizerHolder = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val recognizer: TextRecognizer get() = recognizerHolder.value

    override suspend fun scan(bitmap: Bitmap): Result<List<OcrBlock>> = guarded {
        withContext(Dispatchers.Default) {
            val prepared = prepare(bitmap)
            try {
                recognize(prepared.bitmap, prepared.scale, 0, 0)
            } finally {
                prepared.recycleIfCopy(bitmap)
            }
        }
    }

    override suspend fun scan(uri: Uri): Result<List<OcrBlock>> = guarded {
        val bitmap = withContext(Dispatchers.IO) { BitmapLoader.fromUri(context, uri) }
            ?: throw IOException("Cannot decode image")
        try {
            withContext(Dispatchers.Default) { recognize(bitmap, 1f, 0, 0) }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Multi-pass scan for a photo of a whole panel: one pass over the full image plus 2x2 overlapping tiles
     * (each enlarged up to 2x). Tile readings are preferred where they overlap the full-image reading because
     * they see the digits at a higher effective resolution; lines cut by a tile border are discarded (the
     * neighbouring tile or the full pass contains them whole). Main-safe, never throws.
     */
    suspend fun scanPanel(bitmap: Bitmap): Result<List<OcrBlock>> = guarded {
        withContext(Dispatchers.Default) {
            val prepared = prepare(bitmap)
            try {
                val source = prepared.bitmap
                val toOriginal = prepared.scale
                val full = recognize(source, toOriginal, 0, 0)
                if (maxOf(source.width, source.height) < MIN_TILING_DIMENSION) {
                    full
                } else {
                    val accepted = ArrayList<OcrBlock>()
                    val acceptedBoxes = ArrayList<OcrBox>()
                    for (tile in tilesFor(source.width, source.height)) {
                        ensureActive()
                        val tileBlocks = try {
                            recognizeTile(source, tile, toOriginal)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            // A failed tile (e.g. out of memory) is not fatal: the full pass still covers it.
                            emptyList()
                        }
                        val edge = tile.interiorEdges(source.width, source.height, toOriginal)
                        mergeInto(accepted, acceptedBoxes, tileBlocks) { box -> !edge.touches(box) }
                    }
                    mergeInto(accepted, acceptedBoxes, full) { true }
                    accepted
                }
            } finally {
                prepared.recycleIfCopy(bitmap)
            }
        }
    }

    override fun close() {
        if (recognizerHolder.isInitialized()) {
            try {
                recognizer.close()
            } catch (e: Exception) {
                // Nothing useful to do when releasing fails.
            }
        }
    }

    // ---------------------------------------------------------------------------------------------

    private class Prepared(val bitmap: Bitmap, val scale: Float) {
        fun recycleIfCopy(original: Bitmap) {
            if (bitmap !== original) bitmap.recycle()
        }
    }

    /** Downscales huge bitmaps (never touches the caller's bitmap). [Prepared.scale] maps back to the original. */
    private fun prepare(bitmap: Bitmap): Prepared {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= BitmapLoader.DEFAULT_MAX_DIMENSION) return Prepared(bitmap, 1f)
        val factor = BitmapLoader.DEFAULT_MAX_DIMENSION.toFloat() / longest.toFloat()
        val w = maxOf(1, Math.round(bitmap.width * factor))
        val h = maxOf(1, Math.round(bitmap.height * factor))
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled === bitmap) return Prepared(bitmap, 1f)
        return Prepared(scaled, bitmap.width.toFloat() / w.toFloat())
    }

    private class Tile(val left: Int, val top: Int, val width: Int, val height: Int)

    /** Tile borders that cut through the image (image borders excluded), in original-image pixels. */
    private class Edges(val left: Int?, val top: Int?, val right: Int?, val bottom: Int?, val margin: Int) {
        fun touches(box: OcrBox): Boolean =
            (left != null && box.left <= left + margin) ||
                (top != null && box.top <= top + margin) ||
                (right != null && box.right >= right - margin) ||
                (bottom != null && box.bottom >= bottom - margin)
    }

    private fun Tile.interiorEdges(imageWidth: Int, imageHeight: Int, toOriginal: Float): Edges {
        fun map(v: Int): Int = Math.round(v * toOriginal)
        return Edges(
            left = if (left > 0) map(left) else null,
            top = if (top > 0) map(top) else null,
            right = if (left + width < imageWidth) map(left + width) else null,
            bottom = if (top + height < imageHeight) map(top + height) else null,
            margin = maxOf(3, map(minOf(width, height)) / 100),
        )
    }

    private fun tilesFor(width: Int, height: Int): List<Tile> {
        val tileW = minOf(width, Math.round(width * TILE_FRACTION))
        val tileH = minOf(height, Math.round(height * TILE_FRACTION))
        val xs = listOf(0, width - tileW).distinct()
        val ys = listOf(0, height - tileH).distinct()
        val tiles = ArrayList<Tile>()
        for (y in ys) for (x in xs) tiles.add(Tile(x, y, tileW, tileH))
        return tiles
    }

    private suspend fun recognizeTile(source: Bitmap, tile: Tile, toOriginal: Float): List<OcrBlock> {
        val crop = Bitmap.createBitmap(source, tile.left, tile.top, tile.width, tile.height)
        val longest = maxOf(tile.width, tile.height)
        val zoom = minOf(MAX_TILE_ZOOM, MAX_TILE_DIMENSION.toFloat() / longest.toFloat())
        var input = crop
        var appliedZoom = 1f
        if (zoom > 1.1f) {
            val w = Math.round(tile.width * zoom)
            val h = Math.round(tile.height * zoom)
            val enlarged = Bitmap.createScaledBitmap(crop, w, h, true)
            if (enlarged !== crop) {
                input = enlarged
                appliedZoom = w.toFloat() / tile.width.toFloat()
            }
        }
        try {
            // tile pixel -> source pixel: / appliedZoom + offset ; source pixel -> original pixel: * toOriginal
            return recognize(
                bitmap = input,
                scale = toOriginal / appliedZoom,
                offsetX = Math.round(tile.left * toOriginal),
                offsetY = Math.round(tile.top * toOriginal),
            )
        } finally {
            if (input !== crop) input.recycle()
            if (crop !== source) crop.recycle()
        }
    }

    /** One ML Kit pass. Boxes are mapped as `pixel * scale + offset`. */
    private suspend fun recognize(bitmap: Bitmap, scale: Float, offsetX: Int, offsetY: Int): List<OcrBlock> {
        // The ML Kit task cannot be interrupted and keeps reading [bitmap] on its own thread. Wait for it even
        // when the coroutine is cancelled, so that no caller's finally block recycles a bitmap that is still in
        // use; the cancellation is honoured right after (one pass takes well under a second).
        val text = withContext(NonCancellable) {
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).awaitText()
        }
        currentCoroutineContext().ensureActive()
        val blocks = ArrayList<OcrBlock>()
        for (block in text.textBlocks) {
            val lines = ArrayList<OcrLine>()
            for (line in block.lines) {
                val lineText = line.text
                if (lineText.isBlank()) continue
                val confidence = line.confidence
                lines.add(
                    OcrLine(
                        text = lineText,
                        box = line.boundingBox.toOcrBox(scale, offsetX, offsetY),
                        confidence = if (confidence.isNaN()) null else confidence.coerceIn(0f, 1f),
                    ),
                )
            }
            val blockText = block.text
            if (lines.isEmpty() && blockText.isBlank()) continue
            blocks.add(
                OcrBlock(
                    text = blockText,
                    lines = lines,
                    box = block.boundingBox.toOcrBox(scale, offsetX, offsetY),
                ),
            )
        }
        return blocks
    }

    private fun Rect?.toOcrBox(scale: Float, offsetX: Int, offsetY: Int): OcrBox? {
        if (this == null) return null
        return OcrBox(
            left = Math.round(left * scale) + offsetX,
            top = Math.round(top * scale) + offsetY,
            right = Math.round(right * scale) + offsetX,
            bottom = Math.round(bottom * scale) + offsetY,
        )
    }

    /**
     * Adds the lines of [incoming] that pass [keep] and do not duplicate an already accepted line
     * (same place on the image). Blocks are rebuilt from the surviving lines.
     */
    private fun mergeInto(
        accepted: MutableList<OcrBlock>,
        acceptedBoxes: MutableList<OcrBox>,
        incoming: List<OcrBlock>,
        keep: (OcrBox) -> Boolean,
    ) {
        for (block in incoming) {
            val kept = ArrayList<OcrLine>()
            for (line in block.lines) {
                val box = line.box
                if (box == null) {
                    // Without a position duplicates cannot be detected; such lines are rare, keep them.
                    kept.add(line)
                    continue
                }
                if (!keep(box)) continue
                if (acceptedBoxes.any { overlaps(it, box) }) continue
                kept.add(line)
            }
            if (kept.isEmpty()) continue
            for (line in kept) line.box?.let { acceptedBoxes.add(it) }
            accepted.add(
                OcrBlock(
                    text = kept.joinToString("\n") { it.text },
                    lines = kept,
                    box = unionOf(kept.mapNotNull { it.box }) ?: block.box,
                ),
            )
        }
    }

    private fun overlaps(a: OcrBox, b: OcrBox): Boolean {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        if (w <= 0 || h <= 0) return false
        val intersection = w.toLong() * h.toLong()
        val smaller = minOf(a.width.toLong() * a.height.toLong(), b.width.toLong() * b.height.toLong())
        return smaller > 0 && intersection.toDouble() / smaller.toDouble() >= DUPLICATE_OVERLAP
    }

    private fun unionOf(boxes: List<OcrBox>): OcrBox? {
        if (boxes.isEmpty()) return null
        return OcrBox(
            left = boxes.minOf { it.left },
            top = boxes.minOf { it.top },
            right = boxes.maxOf { it.right },
            bottom = boxes.maxOf { it.bottom },
        )
    }

    private suspend fun Task<Text>.awaitText(): Text = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            continuation.cancel()
        }
    }

    /** Converts every failure except coroutine cancellation into Result.failure. */
    private suspend fun guarded(block: suspend () -> List<OcrBlock>): Result<List<OcrBlock>> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }

    private companion object {
        /** Below this size a single pass already sees every digit at full resolution. */
        const val MIN_TILING_DIMENSION = 1200

        /** Each tile spans 60% of the image side, so neighbouring tiles overlap by 20% of the image. */
        const val TILE_FRACTION = 0.6f
        const val MAX_TILE_ZOOM = 2f
        const val MAX_TILE_DIMENSION = 2560

        /** Share of the smaller box that must be covered for two lines to count as the same text. */
        const val DUPLICATE_OVERLAP = 0.5
    }
}
