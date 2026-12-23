package th.lotto.scan.ocr

import android.graphics.Bitmap
import android.net.Uri
import th.lotto.core.OcrBlock

/**
 * SHARED CONTRACT - on-device text recognition. FINAL interface.
 *
 * Images never leave the device. Functions are main-safe and never throw: failures are Result.failure.
 * The returned blocks feed th.lotto.core.TicketNumberExtractor.extract / extractSingle.
 * Bounding boxes are in pixels of the (upright) image that was scanned.
 */
interface TextScanner {

    /** Recognises text in an UPRIGHT [bitmap] (as delivered by CameraCapture). An image without text -> empty list. */
    suspend fun scan(bitmap: Bitmap): Result<List<OcrBlock>>

    /** Loads the image at [uri] (content:// or file://) with BitmapLoader, honouring EXIF rotation, then scans it. */
    suspend fun scan(uri: Uri): Result<List<OcrBlock>>

    /** Releases the recognizer. The scanner must not be used afterwards. */
    fun close()
}
