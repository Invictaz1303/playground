# Playground

A sandbox for experimenting with code snippets and small utilities.

## Usgae

Clone the repo and run any script directly:

```bash
git clone https://github.com/Invictaz1303/playground.git
cd playground
```

## Contibuting

Feel free to add your own experiments. Keep each snippet in its own file with a short comment explaining what it does.

## สแกนหวย (แอป Android)

แอปช่วยตรวจสลากกินแบ่งรัฐบาล สุ่มเลข และสแกนแผงสลากด้วยกล้อง (OCR บนเครื่อง ไม่อัปโหลดรูป)

- `core/` – ตรรกะล้วน (Kotlin/JVM): ตรวจรางวัล ความน่าจะเป็น การเลือกชุดสลาก ตัวแยกเลขจาก OCR ตัวอ่านผลรางวัล
- `app/` – แอป Android (Jetpack Compose, CameraX, ML Kit)

สลากทุกใบมีโอกาสถูกเท่ากัน แอปไม่ทำนายเลข สถิติย้อนหลังมีไว้เพื่อความบันเทิงเท่านั้น

```bash
./gradlew :core:test            # ทดสอบตรรกะ
./gradlew :app:assembleDebug    # สร้าง APK (ต้องมี Android SDK)
```

ทุกครั้งที่ push GitHub Actions จะสร้าง APK ให้ดาวน์โหลดจากหน้า Actions (artifact `app-debug-apk`)
