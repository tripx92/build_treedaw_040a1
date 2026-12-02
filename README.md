# TreeDAW

Мобильная/десктопная DAW: сессионный запуск клипов + модульная система и Next Actions + Strudel-подобный live-coding + линейный Arrangement + гармония и Slicing.
Единое C++20-ядро (без Android-заголовков) собирается как **Android APK** (JNI + Oboe + Jetpack Compose) и как **Desktop Linux** (miniaudio + Dear ImGui).

## Состав

| Часть | Файлы |
|---|---|
| Ядро (общее) | `app/src/main/cpp/{DSP.h, Effects.h, Instruments.h, Engine.h, Engine.cpp, EngineAudio.cpp, EngineRender.cpp, Arrangement.cpp, Analyzer.h, Stems.h, Strudel.h, Demo.cpp, Params.h, treedaw_api.h, treedaw_api.cpp}` |
| Android | `native-lib.cpp` (JNI + Oboe), `app/src/main/java/com/minidaw/app/*.kt`, Gradle, `.github/workflows/build-apk.yml` |
| Desktop | `desktop/CMakeLists.txt`, `desktop/main.cpp`, `desktop/test_capi.cpp`, `desktop/test_robust.cpp` |

## Сборка APK
Залейте репозиторий на GitHub: Actions → *Build TreeDAW APK* → артефакт `TreeDAW-debug-apk` (`app-debug.apk`).
Локально: `gradle wrapper && ./gradlew assembleDebug`. ABI: arm64-v8a (Xperia 5 II, Galaxy A24).

## Новое в 0.3.2-beta
* **Тональность и гармония (Ableton + М. Хьюитт):** панель `Scale` (по умолчанию **F Minor**) с полным списком из 32 ладов, подсветкой ступеней, притягиванием нот (`Snap to Scale`), генератором аккордов (`+Triad`, `+7th`, `+9th`, каденции), трансформациями клипа (`÷2`, `×2`, `Rev`, `Inv`, `Legato`, `Dup`) и подсказками интервалов в режиме `?`.
* **Slicing и огибающие аудиоклипа:** нарезка аудиоклипа на слайсы (`Slice 4 / 8 / 16 / Transients`) с экспортом в MIDI-дорожку (`Slice → MIDI`) и огибающие клипа (`Fade In/Out`, `Duck`, `Tremolo`, `Gate`).
* **Демо-сет 175 BPM в F Minor:** стартовый Neurofunk / DnB проект по референсу.
* **Адаптивный портретный интерфейс Touch-First:** сетка клипов 6×6 с банками дорожек (`1–6`, `7–12`, `13–18`, `19–24`) и нижней панелью управления (`Cutoff`, `Pan`, `Reverb`, `Delay`, громкость, `M/S/R`).
