# Playground

A sandbox for experimenting with code snippets and small utilities.

## Usage

Clone the repo and run any script directly:

```bash
git clone https://github.com/Invictaz1303/playground.git
cd playground
```

## Projects

### `lucky-draw/` — เว็บแอปจับสลากงานปาร์ตี้บริษัท

เว็บแอปหน้าเดียว (HTML/CSS/JS ล้วน ไม่มี build step) ข้อมูลเก็บใน localStorage ของเบราว์เซอร์

- 🏆 **รางวัลใหญ่** — จับทีละคนหรือหลายคน ระบุผู้มอบ (ผู้บริหาร) ได้ ผู้ที่ได้แล้วจับซ้ำไม่ได้ มีปุ่ม "ไม่อยู่ / สละสิทธิ์" เพื่อคืนรางวัลแล้วจับใหม่
- 🎡 **กงล้อ** — หมุนลุ้นรางวัล หรือหมุนหาผู้โชคดีจากรายชื่อ
- 🎮 **เกมลุ้นโชค** — พนักงานกดเล่นเอง: กล่องปริศนา, ทอยเต๋าสู้เจ้ามือ, เป่ายิ้งฉุบ
- 📋 **ผลรางวัล** — ยกเลิกผลรายรายการ และดาวน์โหลด CSV
- ⚙️ **จัดการ** — เพิ่ม/ลบพนักงาน (วางทีละหลายคนได้), เพิ่ม/ลบรางวัลและปรับจำนวน, สำรอง/กู้คืนข้อมูล

ลองในเครื่อง: เปิด `lucky-draw/public/index.html` ในเบราว์เซอร์ได้เลย

Deploy ขึ้น Cloudflare Workers (static assets):

```bash
cd lucky-draw
npx wrangler deploy
```

## Contributing

Feel free to add your own experiments. Keep each snippet in its own file with a short comment explaining what it does.
