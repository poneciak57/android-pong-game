# Pong Android

Multiplayer Pong na Androida — projekt iteracyjny. Iter 1 implementuje lokalną grę 1v1 na jednym urządzeniu ze sterowaniem dotykiem.

## Wymagania

- Android Studio Hedgehog (2023.1) lub nowszy
- JDK 11+
- Android SDK: min API 26 (Android 8.0), target API 36
- Urządzenie/emulator z Android 8.0+

## Uruchomienie

### Android Studio

1. Otwórz Android Studio → **Open** → wybierz folder projektu
2. Poczekaj na synchronizację Gradle (pobierze zależności)
3. Podłącz urządzenie z włączonym **USB Debugging** lub uruchom emulator
4. Kliknij **Run ▶** lub `Shift+F10`

### Wiersz poleceń

```bash
# Sklonuj i wejdź do folderu projektu
./gradlew assembleDebug          # build APK
./gradlew installDebug           # build + install na podłączonym urządzeniu

# Testy jednostkowe
./gradlew test

# Testy instrumentowane (wymagają urządzenia/emulatora)
./gradlew connectedAndroidTest
```

APK po buildzie znajdziesz w: `app/build/outputs/apk/debug/app-debug.apk`

## Struktura projektu

```
app/src/main/java/com/example/pong/
├── MainActivity.kt              — punkt wejścia, NavHost
├── navigation/
│   └── AppNavigation.kt         — Compose Navigation, wszystkie trasy
├── engine/
│   └── GameEngine.kt            — fizyka piłki, kolizje, wynik
├── model/
│   └── GameState.kt             — data class stanu gry
└── ui/
    ├── menu/                    — ekran główny
    ├── lobby/                   — placeholder BT ("graj lokalnie")
    ├── game/                    — Canvas gry, GameViewModel, PauseDialog
    ├── gameover/                — ekran wyników + rematch
    ├── stats/                   — statystyki (stub w iter1)
    ├── settings/                — limit punktów (SharedPreferences)
    └── theme/                   — ciemny motyw Material3
```

## Jak grać (Iter 1 — tryb lokalny)

1. **Nowa gra** → Lobby → **Graj lokalnie**
2. Przeciągnij palcem **poziomo** po ekranie — steruje dolną paletką (ty)
3. Górna paletka to CPU (śledzi piłkę z opóźnieniem, można pokonać)
4. Punkt: piłka mija paletkę przeciwnika
5. Domyślnie mecz do **7 punktów** (zmień w Ustawieniach)
6. Przycisk ⏸ pauzuje grę

## Iteracje

| Iter | Status | Opis |
|------|--------|------|
| **1** | ✅ Done | UI + lokalna fizyka, sterowanie dotykiem |
| **2** | Planned | Bluetooth multiplayer + żyroskop |
| **3** | Planned | Room DB, audio SoundPool, finalizacja UX |

## Technologie

- Kotlin + Jetpack Compose
- Compose Navigation
- Material 3 Dark Theme
- Kotlin Coroutines + StateFlow
- SharedPreferences (ustawienia)
- JUnit 4 (testy jednostkowe)
