# Iter 3: Baza danych, Audio, Finalizacja UX

**Termin:** 2–3 czerwca 2026
**Demo:** Kompletna aplikacja na 2 telefonach — historia wyników, dźwięki, dopracowane UI.
**Warunek wejścia:** Iter 2 ukończona i zatwierdzona (`iter2-done`).
**Ref:** [DesignDock.md](DesignDock.md)

---

## Cel iteracji

Uzupełnić cztery brakujące peryferyjne elementy i dopracować UX:
1. **Room DB** — zapis i wyświetlanie historii rozgrywek
2. **SoundPool** — efekty dźwiękowe
3. **Szlify UX** — animacje, splash screen, wizualne feedback
4. **Stabilizacja** — testy na różnych urządzeniach, bugfixing

Po tej iteracji aplikacja jest gotowa do prezentacji i oceny.

---

## Struktura plików (nowe / zmienione)

```
app/src/main/java/com/example/pong/
├── db/
│   ├── AppDatabase.kt                 (RoomDatabase, singleton)
│   ├── GameRecord.kt                  (@Entity)
│   ├── GameDao.kt                     (@Dao z Flow)
│   └── DatabaseModule.kt             (factory / provider)
├── repository/
│   └── StatsRepository.kt             (zastępuje stub z Iter 1)
├── audio/
│   └── AudioController.kt             (SoundPool wrapper)
├── ui/
│   ├── stats/
│   │   ├── StatsScreen.kt             (zastępuje stub z Iter 1)
│   │   └── StatsViewModel.kt          (zastępuje stub z Iter 1)
│   ├── game/
│   │   └── GameViewModel.kt           (modyfikacja: wywołanie saveGame + audio)
│   └── splash/
│       └── SplashScreen.kt            (nowy)
└── app/src/main/res/raw/
    ├── hit.wav
    ├── wall.wav
    ├── point.wav
    ├── win.wav
    └── lose.wav
```

---

## User Stories

### Story 1: Zapis rozgrywki do bazy danych

**As a** gracz
**I want** żeby wynik każdej zakończonej gry był automatycznie zapisywany
**So that** mogę śledzić swoją historię bez ręcznego działania

**Acceptance Criteria:**

*Scenariusz 1: Automatyczny zapis*
- Given skończyła się gra (event GAME_OVER)
- When `GameViewModel` przetwarza GAME_OVER
- Then `StatsRepository.saveGame()` zapisuje `GameRecord` z wynikiem, wygranym/przegranym, czasem trwania, nazwą BT urządzenia przeciwnika
- And zapis jest asynchroniczny (nie blokuje UI)

*Scenariusz 2: Dane w rekordzie*
- Given gra trwała 3 minuty 24 sekundy, wynik 7:5, wygrana
- When rekord jest zapisywany
- Then `GameRecord` zawiera: `playedAt = epoch ms`, `myScore = 7`, `oppScore = 5`, `won = true`, `durationSeconds = 204`, `btDeviceName = "Xiaomi 12"` (lub "LOCAL" dla trybu local)

*Scenariusz 3: Tryb lokalny*
- Given gra zakończona w trybie LOCAL (jeden telefon)
- Then rekord jest zapisywany z `btDeviceName = "LOCAL"`
- And `won` jest ustawione dla gracza sterowanego dotykiem (hosta)

**Definition of Done:**
- [ ] `AppDatabase` z `GameDao` i `GameRecord` Entity
- [ ] `StatsRepository.saveGame(record: GameRecord): Unit` (suspend)
- [ ] `GameViewModel` wywołuje `saveGame` po GAME_OVER (w viewModelScope)
- [ ] Baza tworzona z `Room.databaseBuilder`, singleton w Application
- [ ] `durationSeconds` liczony od startu gry do GAME_OVER
- [ ] Unit test: insert + query działa poprawnie

---

### Story 2: Ekran statystyk z historią rozgrywek

**As a** gracz
**I want** zobaczyć listę ostatnich rozgrywek i swój win/loss ratio
**So that** mogę śledzić swoje postępy i historię gier

**Acceptance Criteria:**

*Scenariusz 1: Lista rozgrywek*
- Given mam co najmniej jedną zakończoną grę w bazie
- When wchodzę na ekran Statystyki
- Then widzę `LazyColumn` z listą rozgrywek posortowanych od najnowszej
- And każdy wiersz pokazuje: datę, wynik (np. "7 : 5"), wygraną/przegraną (kolor/ikona), czas trwania, nazwę przeciwnika

*Scenariusz 2: Win/loss ratio*
- Given mam historię gier w bazie
- When wchodzę na Statystyki
- Then widzę na górze sekcję z: liczba wygranych / liczba wszystkich gier, procent wygranych

*Scenariusz 3: Brak rozgrywek*
- Given baza jest pusta
- When wchodzę na Statystyki
- Then widzę komunikat "Zagraj swoją pierwszą grę!"

*Scenariusz 4: Reaktywność*
- Given jestem na StatsScreen
- When w tle zakończy się nowa gra
- Then lista aktualizuje się automatycznie (Flow → StateFlow → recomposition)

**Definition of Done:**
- [ ] `StatsViewModel` obserwuje `GameDao.getAll(): Flow<List<GameRecord>>`
- [ ] `StatsScreen` z `LazyColumn`, każdy item = wyniki jednej gry
- [ ] Sekcja summary (wins / total / ratio) na górze
- [ ] Pusty stan z komunikatem
- [ ] Data formatowana jako "dd MMM yyyy HH:mm"
- [ ] Wygrany/przegrany: zielony/czerwony tekst lub ikona

---

### Story 3: Efekty dźwiękowe (SoundPool)

**As a** gracz
**I want** słyszeć dźwięki przy ważnych zdarzeniach gry
**So that** gra jest bardziej immersive i interaktywna

**Acceptance Criteria:**

*Scenariusz 1: Dźwięk odbicia od paletki*
- Given piłka trafia w paletkę
- When `GameEngine` wykryje kolizję z paletką
- Then odtwarzany jest `hit.wav` (krótki klik/pik)
- And dźwięk odtwarzany jest natychmiast (bez zauważalnego opóźnienia)

*Scenariusz 2: Dźwięk odbicia od ściany*
- Given piłka trafia w ścianę (górną lub dolną)
- When kolizja ze ścianą jest wykryta
- Then odtwarzany jest `wall.wav` (cięższy dźwięk)

*Scenariusz 3: Dźwięk punktu*
- Given gracz zdobywa punkt
- When `GameEngine` emituje event POINT
- Then odtwarzany jest `point.wav`

*Scenariusz 4: Dźwięk końca gry*
- Given gra się kończy
- When GAME_OVER event z `winner == ME`
- Then odtwarzany jest `win.wav`
- When GAME_OVER event z `winner == OPPONENT`
- Then odtwarzany jest `lose.wav`

*Scenariusz 5: Wyciszenie / brak dźwięku*
- Given telefon jest w trybie cichym lub dźwięk aplikacji jest wyłączony
- Then dźwięki nie są odtwarzane (system audio respektowany)

**Definition of Done:**
- [ ] `AudioController` z `SoundPool` ładującym 5 plików z `res/raw/`
- [ ] Metody: `playHit()`, `playWall()`, `playPoint()`, `playWin()`, `playLose()`
- [ ] `AudioController` inicjalizowany w `GameViewModel`, `release()` w `onCleared()`
- [ ] Pliki WAV dodane do `res/raw/` (max ~50KB każdy, format mono 44.1kHz)
- [ ] `GameEngine` emituje eventy audio (lub `GameViewModel` mapuje stan → dźwięk)
- [ ] Brak ANR — `SoundPool.play()` jest thread-safe

---

### Story 4: Splash screen

**As a** użytkownik
**I want** zobaczyć ekran powitalny przy uruchomieniu aplikacji
**So that** aplikacja wygląda profesjonalnie i inicjalizacja odbywa się w tle

**Acceptance Criteria:**

*Scenariusz 1: Wyświetlenie splash screena*
- Given uruchamiam aplikację
- When Activity startuje
- Then widzę splash screen z nazwą "Multiplayer Pong" i ikoną przez ~1.5 s
- And w tym czasie `AppDatabase` jest inicjalizowana

*Scenariusz 2: Przejście do menu*
- Given upłynął czas splash screena i baza jest gotowa
- Then automatycznie przechodzę do MenuScreen
- And splash screen nie jest dostępny przez "Back"

**Definition of Done:**
- [ ] `SplashScreen` composable lub Android 12 SplashScreen API
- [ ] Inicjalizacja `AppDatabase` podczas splash (background coroutine)
- [ ] `popUpTo("splash") { inclusive = true }` w nawigacji po splashu
- [ ] Czas: min 1s, max 2s (nie blokować przy wolnej inicjalizacji)

---

### Story 5: Animacje UI i visual feedback

**As a** gracz
**I want** płynne animacje przy przejściach ekranów i wizualny feedback przy zdarzeniach gry
**So that** aplikacja czuje się dopracowana i responsywna

**Acceptance Criteria:**

*Scenariusz 1: Animacje przejść*
- Given nawiguję między ekranami
- When NavController wykonuje nawigację
- Then przejście ma animację fade lub slide (Compose `AnimatedNavHost` lub `enterTransition`)
- And animacja trwa 200–300 ms

*Scenariusz 2: Flash przy zdobyciu punktu*
- Given gracz zdobywa punkt
- When event POINT jest emitowany
- Then wynik po stronie zdobywcy pulsuje / zmienia kolor przez 0.5 s (animacja w Compose)

*Scenariusz 3: Visual feedback przy pauzie*
- Given klikam przycisk pauzy
- When PauseDialog się pojawia
- Then tło (Canvas) jest przyciemnione — nakładka z alpha 0.5

**Definition of Done:**
- [ ] `AnimatedNavHost` z `fadeIn/fadeOut` dla wszystkich przejść
- [ ] Score pulse animacja: `animateColorAsState` lub `animateFloatAsState` na wartości wyniku
- [ ] PauseDialog z tłem overlay: `Box` z `Color.Black.copy(alpha = 0.5f)` nad Canvas
- [ ] Brak janku animacji (profiler: stable 60fps podczas animacji)

---

### Story 6: Testy stabilizacyjne na urządzeniach

**As a** developer
**I want** upewnić się że aplikacja działa poprawnie na co najmniej 2 różnych urządzeniach
**So that** prezentacja jest wolna od crashy i nieoczekiwanych błędów

**Acceptance Criteria:**

*Scenariusz 1: Kompatybilność*
- Given testuję na urządzeniu z Android 8.0 (minSdk 26) i urządzeniu z Android 14
- Then aplikacja uruchamia się, gra działa, BT działa, statystyki się zapisują
- And brak crashy w crashlytics / logcat na obu urządzeniach

*Scenariusz 2: Różne rozdzielczości*
- Given urządzenia mają różne rozdzielczości (np. 1080×2400 i 720×1600)
- Then Canvas skaluje się poprawnie, paletki i piłka są widoczne i proporcjonalne

*Scenariusz 3: Rotacja / zmiana orientacji*
- Given gra trwa
- When (przypadkowo) system próbuje zmienić orientację
- Then orientacja pozostaje landscape (ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
- And gra nie jest przerywana

**Definition of Done:**
- [ ] Testy ręczne na min. 2 fizycznych urządzeniach z różnymi wersjami Android
- [ ] Logcat czysty (brak FATAL EXCEPTION, brak ANR)
- [ ] Canvas poprawnie skaluje na różnych rozdzielczościach
- [ ] `android:screenOrientation="landscape"` w Manifeście dla MainActivity
- [ ] Stress test: 10 gier z rzędu bez restartu aplikacji

---

## Zmiany w konfiguracji projektu

### build.gradle.kts (app) — nowe zależności

```kotlin
// Room
implementation("androidx.room:room-runtime:2.6.1")
implementation("androidx.room:room-ktx:2.6.1")
ksp("androidx.room:room-compiler:2.6.1")

// KSP plugin (jeśli nie ma)
// w plugins: id("com.google.devtools.ksp")
```

### AndroidManifest.xml

Brak nowych uprawnień — SoundPool i Room nie wymagają uprawnień systemowych.

---

## Out of Scope (Iter 3)

- Reconnect po utracie połączenia BT
- Push notifications
- Multiplayer przez Internet
- Leaderboard / ranking globalny
- Tryb AI (bot)
- Eksport statystyk

---

## Checklist gotowości (Definition of Done iteracji)

- [ ] Historia rozgrywek zapisywana i wyświetlana poprawnie
- [ ] Statystyki (win/loss ratio) obliczane poprawnie
- [ ] Dźwięki odtwarzane przy wszystkich 5 zdarzeniach
- [ ] Splash screen wyświetlany przy starcie
- [ ] Animacje przejść działają płynnie
- [ ] Testy na min. 2 fizycznych urządzeniach — brak crashy
- [ ] Aplikacja działa na minSdk 26 (Android 8.0)
- [ ] Commit z tagiem `iter3-done`
- [ ] Aplikacja gotowa do prezentacji
