package th.lotto.scan.ui.common

/**
 * Thai user-facing texts of [CameraCapture].
 * Kept next to the composable (instead of res/values/strings_camera.xml) so the camera component is
 * self-contained; move them to resources if the app is ever localised.
 */
internal object CameraStrings {
    const val PERMISSION_RATIONALE: String =
        "แอปต้องใช้กล้องเพื่อถ่ายรูปสลากและอ่านตัวเลขให้อัตโนมัติ รูปจะถูกประมวลผลในเครื่องนี้เท่านั้น"
    const val PERMISSION_DENIED: String =
        "ยังไม่ได้รับอนุญาตให้ใช้กล้อง จึงถ่ายรูปสลากไม่ได้ " +
            "กด “อนุญาตใช้กล้อง” เพื่อขออีกครั้ง หรือเปิดสิทธิ์กล้องในการตั้งค่าแอป"
    const val PERMISSION_GRANT: String = "อนุญาตใช้กล้อง"
    const val OPEN_SETTINGS: String = "เปิดการตั้งค่าแอป"
    const val NO_CAMERA: String = "อุปกรณ์นี้ไม่มีกล้องที่ใช้งานได้"
    const val GALLERY_ALTERNATIVE: String = "หรือเลือกรูปที่ถ่ายไว้แล้วจากแกลเลอรีได้โดยไม่ต้องใช้กล้อง"

    const val GALLERY: String = "แกลเลอรี"
    const val SHUTTER: String = "ถ่ายรูป"
    const val TORCH_ON: String = "ไฟฉาย: เปิด"
    const val TORCH_OFF: String = "ไฟฉาย: ปิด"

    const val ERROR_CAMERA: String = "เปิดกล้องไม่สำเร็จ กรุณาลองใหม่ หรือเลือกรูปจากแกลเลอรี"
    const val ERROR_CAPTURE: String = "ถ่ายรูปไม่สำเร็จ กรุณาลองอีกครั้ง"
    const val ERROR_GALLERY: String = "เปิดรูปที่เลือกไม่ได้ กรุณาเลือกรูปอื่น"
}
