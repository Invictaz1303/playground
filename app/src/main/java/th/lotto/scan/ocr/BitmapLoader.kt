package th.lotto.scan.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri

/** Image decoding helpers shared by CameraCapture (camera + gallery path) and MlKitTextScanner. */
object BitmapLoader {
    /** Longest side, in pixels, of bitmaps handed to OCR. Large enough to read a whole vendor panel. */
    const val DEFAULT_MAX_DIMENSION: Int = 2560

    /**
     * Decodes the image at [uri]. Blocking: call from Dispatchers.IO.
     * Subsamples so the longest side is <= [maxDimension], applies EXIF orientation
     * (android.media.ExifInterface on API 24+ via an InputStream), returns ARGB_8888.
     * Returns null when the image cannot be opened or decoded.
     */
    fun fromUri(context: Context, uri: Uri, maxDimension: Int = DEFAULT_MAX_DIMENSION): Bitmap? {
        return try {
            val resolver = context.contentResolver

            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            // With inJustDecodeBounds the decoder returns null and only fills in the size.
            val boundsStream = resolver.openInputStream(uri) ?: return null
            boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options()
            options.inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxDimension)
            options.inPreferredConfig = Bitmap.Config.ARGB_8888
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return null

            val orientation = try {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (e: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            transform(decoded, exifMatrix(orientation), maxDimension)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /**
     * Decodes an in-memory JPEG (e.g. a CameraX ImageProxy buffer), subsampling while decoding so a
     * full-resolution sensor image never has to be held as ARGB, cuts out [crop] (in pixels of the
     * encoded, not yet rotated image; null = whole image), then rotates clockwise by
     * [rotationDegrees] and limits the longest side to [maxDimension]. Returns null when undecodable.
     */
    fun fromJpegBytes(
        bytes: ByteArray,
        rotationDegrees: Int = 0,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        crop: Rect? = null,
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val fullWidth = bounds.outWidth
            val fullHeight = bounds.outHeight
            val region = crop?.let {
                Rect(
                    it.left.coerceIn(0, fullWidth),
                    it.top.coerceIn(0, fullHeight),
                    it.right.coerceIn(0, fullWidth),
                    it.bottom.coerceIn(0, fullHeight),
                )
            }?.takeIf {
                it.width() > 0 && it.height() > 0 && (it.width() < fullWidth || it.height() < fullHeight)
            }

            val options = BitmapFactory.Options()
            options.inSampleSize = sampleSizeFor(
                region?.width() ?: fullWidth,
                region?.height() ?: fullHeight,
                maxDimension,
            )
            options.inPreferredConfig = Bitmap.Config.ARGB_8888
            var decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

            if (region != null) {
                // The decoder may round the subsampled size, so map the crop with the real ratio.
                val sx = decoded.width.toFloat() / fullWidth.toFloat()
                val sy = decoded.height.toFloat() / fullHeight.toFloat()
                val left = (region.left * sx).toInt().coerceIn(0, decoded.width - 1)
                val top = (region.top * sy).toInt().coerceIn(0, decoded.height - 1)
                val width = (region.width() * sx).toInt().coerceIn(1, decoded.width - left)
                val height = (region.height() * sy).toInt().coerceIn(1, decoded.height - top)
                val cropped = Bitmap.createBitmap(decoded, left, top, width, height)
                if (cropped !== decoded) {
                    decoded.recycle()
                    decoded = cropped
                }
            }
            normalize(decoded, rotationDegrees, maxDimension)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /**
     * Returns [bitmap] rotated clockwise by [degrees] (0/90/180/270) and scaled so the longest side is
     * <= [maxDimension], as ARGB_8888. When a new bitmap has to be created the input [bitmap] is recycled,
     * so callers must only keep using the returned instance.
     */
    fun normalize(bitmap: Bitmap, degrees: Int = 0, maxDimension: Int = DEFAULT_MAX_DIMENSION): Bitmap {
        val matrix = Matrix()
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized != 0) matrix.postRotate(normalized.toFloat())
        return transform(bitmap, matrix, maxDimension)
    }

    /** Largest power-of-two subsampling that keeps the longest side >= [maxDimension]. */
    private fun sampleSizeFor(width: Int, height: Int, maxDimension: Int): Int {
        val longest = maxOf(width, height)
        val limit = maxOf(1, maxDimension)
        var sample = 1
        while (longest / (sample * 2) >= limit) sample *= 2
        return sample
    }

    private fun exifMatrix(orientation: Int): Matrix {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
            else -> Unit
        }
        return m
    }

    /** Applies [matrix] plus the down-scaling for [maxDimension]; always returns an ARGB_8888 bitmap. */
    private fun transform(source: Bitmap, matrix: Matrix, maxDimension: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        val limit = maxOf(1, maxDimension)
        if (longest > limit) {
            val scale = limit.toFloat() / longest.toFloat()
            matrix.postScale(scale, scale)
        }
        var result = source
        if (!matrix.isIdentity) {
            val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (transformed !== source) {
                source.recycle()
                result = transformed
            }
        }
        if (result.config != Bitmap.Config.ARGB_8888) {
            val converted = result.copy(Bitmap.Config.ARGB_8888, false)
            if (converted != null && converted !== result) {
                result.recycle()
                result = converted
            }
        }
        return result
    }
}
