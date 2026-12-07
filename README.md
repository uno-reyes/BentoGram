# BentoGram 🍱

A 100% offline-first hybrid native Android fitness, kitchen-scale nutrition, supplement, weight-loss coaching, and body-trend app built in **Kotlin**, **Jetpack Compose**, **Material 3**, and **Room (KSP)**.

Optimized for smooth 60 FPS performance on entry/mid-level Android devices (e.g., Realme C61 / Unisoc T612) with 480p throttled (15–20 FPS) CameraX pipelines and **$0 backend costs**.

## ✨ Highlights
- **Matcha & Warm Bento Design:** Light & Dark themes, custom Jetpack Compose Canvas mascots (breathing Onigiri on a mini kitchen scale with Fasting sleep mask, steaming Sleepy Coffee Mug, Bento Box logo), rolling odometer numbers, springy macro rings, liquid-fill hydration bar, and confetti bursts.
- **Cozy Sound Engine (`BentoSoundEngine`):** 11 procedurally synthesized warm PCM sound effects cached into `SoundPool` with zero external `.mp3` dependencies and automatic Silent/Vibrate/DND/call muting.
- **Snap → Name → Weight → Auto Macros & Micros:** Log food right on Today with camera/gallery photos, automatic History → 106+ Verified Everyday/Filipino DB → optional Gemini AI resolution, plus full date-grouped Food History.
- **Kitchen-Scale Engine & 4-Mode Offline Scanner:** Tare/Cumulative Plating, Bowl Presets, Raw↔Cooked converter, Batch Pot Splitter, Taglish Voice/Text parser, bundled ML Kit Label OCR, Scale LCD reader, Ingredient Red-Flag scanner, Menu picks, Barcode lookup, and LiteRT Food ID.
- **Eat Now & 7 Weight-Loss Techniques:** 3-state Lock Engine, Scale-to-Unlock, Weekly Calorie Banking, Volume Eating Satiety Score, Intermittent Fasting (*Kitchen Closed*), NEAT Step-Floor Protection, Protein/Fiber Pacing + Liquid Calorie Nudge, Planned Refeed Days, and 10-Minute Craving Pause.
- **Body Metrics, Multi-Range Trends & Ghost Camera Vault:** Exact Birthday age, U.S. Navy Body Fat %, Adaptive TDEE, Goal-Date Reverse Calculator with safety guardrails, animated 7D–All Time trend chart, AI Trend Detective, PIN-locked Ghost Camera (30% overlay), Health Connect sync, and Jetpack Glance Home Widget.

## 🚀 Build & Run
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
- **Min SDK:** 26 • **Target SDK:** 35
- **Optional AI:** Add a free Gemini Developer API key in **Settings** (stored locally via `EncryptedSharedPreferences`). The app works 100% offline without one.
