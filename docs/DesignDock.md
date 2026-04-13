# Design Doc: Multiplayer Pong — Android

## Cel dokumentu

Ten dokument opisuje architekturę, decyzje techniczne i plan implementacji aplikacji Multiplayer Pong na Androida. Jest bazą dla wszystkich sesji implementacyjnych — każda iteracja ma osobny plik z user stories i acceptance criteria.

---

## 1. Przegląd projektu

Klasyczna gra Pong dla dwóch graczy, gdzie każdy gracz używa własnego telefonu z Androidem. Gracze łączą się przez Bluetooth Classic (peer-to-peer, bez serwera). Sterowanie odbywa się przez pochylenie telefonu — żyroskop mapuje obrót wokół osi Z na ruch paletki.

**Cel użytkownika:** dwie osoby stają naprzeciw siebie, parują telefony przez BT, gra startuje w ciągu kilku sekund, po zakończeniu widać historię wyników.

**Zakres projektu:**
- Lokalna fizyka gry renderowana na Canvas API
- Bluetooth Classic RFCOMM — model autorytarny (host liczy fizykę)
- Sterowanie żyroskopem z kalibracją i regulacją czułości
- Room DB — historia rozgrywek
- SoundPool — efekty dźwiękowe
- Jetpack Compose — cały UI

**Poza zakresem:**
- BLE (Bluetooth Low Energy)
- Internet / zdalny serwer
- Więcej niż 2 graczy
- Tryb AI (bot)
- Reconnect po rozłączeniu

---

## 2. Architektura systemu

### Wzorzec: MVVM + Repository

```
UI (Jetpack Compose)
    ↕ StateFlow / events
ViewModel (per screen)
    ↕
GameRepository  ──────────────────────────────────┐
    ├── GameEngine          (fizyka, pętla gry)    │
    ├── BluetoothManager    (RFCOMM, protokół)     │
    ├── GyroscopeController (SensorManager)        │
    └── StatsRepository     (Room DAO)             │
                                                   │
         Room DB ←─────────────────────────────────┘
```

### Komponenty i odpowiedzialności

| Komponent | Plik | Odpowiedzialność |
|:---|:---|:---|
| `GameEngine` | `engine/GameEngine.kt` | Fizyka piłki, kolizje, wynik, warunek wygranej, game loop (Choreographer) |
| `BluetoothManager` | `bt/BluetoothManager.kt` | Scan, connect, accept, wysyłanie/odbieranie pakietów JSON przez RFCOMM |
| `GyroscopeController` | `sensor/GyroscopeController.kt` | Rejestracja `TYPE_GYROSCOPE`, kalibracja, delta → pozycja paletki |
| `GameRepository` | `repository/GameRepository.kt` | Koordynacja silnika, BT i sensora; StateFlow do ViewModel |
| `StatsRepository` | `repository/StatsRepository.kt` | CRUD Room DB (`GameDao`) |
| ViewModels | `ui/*/ViewModel.kt` | Stan ekranu, obsługa eventów UI, delegacja do Repository |

### Nawigacja

Compose Navigation z NavController. Trasy:

```
menu
├── lobby_host
│   └── game/{role}
│       ├── pause (dialog overlay)
│       └── game_over
│           └── menu | game/{role} (rematch)
├── scan_bt
│   └── game/{role}
├── stats
└── settings
```

Argument `role: String` — `"HOST"` lub `"CLIENT"` — GameScreen używa go do decyzji kto renderuje jaką perspektywę i czy wysyła STATE czy INPUT.

---

## 3. Protokół Bluetooth

### Warstwa transportowa

- **Bluetooth Classic RFCOMM** — BluetoothServerSocket (host) / BluetoothSocket (klient)
- UUID SPP: `00001101-0000-1000-8000-00805F9B34FB`
- Kanał I/O: dedykowany coroutine na `Dispatchers.IO`
- Format: JSON UTF-8, wiersze zakończone `\n` (linia = jeden pakiet)

### Typy pakietów

| Typ | Kierunek | Pola | Cel |
|:---|:---|:---|:---|
| `HELLO` | oba → | `version: Int` | Handshake, weryfikacja wersji protokołu |
| `STATE` | host → klient | `paddleHostX, paddleClientX, ballX, ballY, scoreHost, scoreClient, ts` | Pełny stan gry co ~67ms |
| `INPUT` | klient → host | `paddleX: Float, ts: Long` | Pozycja paletki klienta |
| `EVENT` | oba → | `name: String` (POINT, PAUSE, RESUME, GAME_OVER) | Zdarzenia gry |
| `DISCONNECT` | oba → | — | Czysty disconnect przed zamknięciem |

### Przykładowy pakiet STATE

```json
{"type":"STATE","paddleHostX":0.45,"paddleClientX":0.62,"ballX":0.52,"ballY":0.31,"scoreHost":3,"scoreClient":2,"ts":1712345678901}
```

### Taktowanie i synchronizacja

- Rendering: **60 FPS** (Choreographer.doFrame)
- Wysyłka STATE: **15×/s** (co 4 klatki) — ~1 KB/s margines dla BT Classic
- Klient **interpoluje** pozycje między dwoma ostatnio odebranymi stanami → brak widocznych skoków
- Timeout połączenia: **5 s** → ekran błędu → powrót do menu
- Rozłączenie podczas gry → natychmiastowy powrót do menu (bez reconnect)

### Model autorytarny

Host jest jedynym źródłem prawdy o stanie gry:
- Host oblicza całą fizykę (piłka, kolizje, wynik)
- Host odbiera `INPUT` od klienta i aktualizuje pozycję paletki klienta przed obliczeniem fizyki
- Klient **nie** liczy fizyki — renderuje ostatni odebrany STATE + interpolację
- Eliminuje desynchronizację bez potrzeby reconciliation

---

## 4. Fizyka gry

### Układ współrzędnych

Wszystkie pozycje znormalizowane `[0.0, 1.0]` — niezależne od rozdzielczości ekranu. Orientacja **landscape**. Oś X = poziomo, oś Y = pionowo.

Paletka hosta: dolna krawędź (y ≈ 0.9). Paletka klienta: górna krawędź (y ≈ 0.1). Każdy gracz widzi swoją paletkę na dole ekranu — perspektywa jest odwrócona dla klienta.

### Parametry fizyki

| Element | Wartość (znormalizowana) |
|:---|:---|
| Szerokość paletki | 0.15 |
| Grubość paletki | 0.02 |
| Promień piłki | 0.015 |
| Prędkość startowa | 0.4 j/s |
| Przyrost prędkości przy odbiciu | ×1.05 |
| Prędkość maksymalna | 1.2 j/s |

### Pętla gry (host)

```
każda klatka (Choreographer ~16.67ms):
1. Odczyt wejścia żyroskopu → paddleHost.x
2. Odczyt ostatniego INPUT z BT → paddleClient.x
3. GameEngine.update(dt)
   a. ball.x += ball.vx * dt
   b. ball.y += ball.vy * dt
   c. kolizja ze ścianami (y < 0 || y > 1) → vy *= -1
   d. kolizja z paletką → vx *= -1, efekt skrętny, speed *= 1.05
   e. piłka minęła paletkę → punkt, reset piłki
4. Co 4 klatki: wyślij STATE przez BT
5. Emit stanu do UI StateFlow
```

### Odbicie z efektem skrętnym

```kotlin
val hitOffset = (ball.x - paddle.centerX) / (PADDLE_WIDTH / 2f)
ball.vy += hitOffset * 0.3f  // spin
ball.speed = minOf(ball.speed * 1.05f, MAX_SPEED)
```

---

## 5. Sterowanie żyroskopem

### Rejestracja

```kotlin
sensorManager.registerListener(
    gyroscopeController,
    sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE),
    SensorManager.SENSOR_DELAY_GAME  // ~50 Hz
)
```

### Logika delta → pozycja

```kotlin
// values[2] = obrót wokół osi Z (landscape)
val delta = event.values[2] - calibrationOffset
paddleVelocity = delta * sensitivity
paddleX = (paddleX + paddleVelocity * dt).coerceIn(0f, 1f - PADDLE_WIDTH)
```

### Kalibracja

Przy starcie gry (lub na żądanie): zbierz 30 próbek `values[2]`, oblicz średnią jako `calibrationOffset`. Niweluje naturalne pochylenie przy trzymaniu telefonu.

### Czułość

Ustawienie użytkownika: `sensitivity: Float` w zakresie `1.0 – 6.0`, domyślnie `3.0`. Persystowane w `SharedPreferences` (Settings screen).

---

## 6. Baza danych (Room)

### Encja

```kotlin
@Entity(tableName = "game_records")
data class GameRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val playedAt: Long,           // epoch ms
    val myScore: Int,
    val oppScore: Int,
    val won: Boolean,
    val durationSeconds: Int,
    val btDeviceName: String      // nazwa urządzenia przeciwnika
)
```

### DAO

```kotlin
@Dao
interface GameDao {
    @Query("SELECT * FROM game_records ORDER BY playedAt DESC")
    fun getAll(): Flow<List<GameRecord>>

    @Query("SELECT COUNT(*) FROM game_records WHERE won = 1")
    suspend fun winsCount(): Int

    @Query("SELECT COUNT(*) FROM game_records")
    suspend fun totalCount(): Int

    @Insert
    suspend fun insert(record: GameRecord)
}
```

### Zapis po meczu

`StatsRepository.saveGame()` wywoływane przez `GameRepository` po odebraniu eventu `GAME_OVER` — zapisuje wynik, czas trwania, nazwę urządzenia BT.

---

## 7. Audio (SoundPool)

4 dźwięki, ładowane z `res/raw/`:

| Plik | Zdarzenie |
|:---|:---|
| `hit.wav` | Odbicie piłki od paletki |
| `wall.wav` | Odbicie od ściany |
| `point.wav` | Zdobycie punktu |
| `win.wav` | Koniec gry (wygrana) |
| `lose.wav` | Koniec gry (przegrana) |

Odtwarzanie na `Dispatchers.Main` — SoundPool jest thread-safe, ale callback UI wymaga main thread.

---

## 8. Ekrany i UI

### 8 ekranów

| Ekran | Route | Opis |
|:---|:---|:---|
| Menu główne | `menu` | Przyciski: Nowa gra, Dołącz, Statystyki, Ustawienia |
| Lobby hosta | `lobby_host` | Adres MAC / nazwa BT, spinner oczekiwania |
| Skanowanie BT | `scan_bt` | Lista urządzeń w zasięgu, kliknięcie = connect |
| Gra | `game/{role}` | Canvas: paletki, piłka, wynik, linia środkowa |
| Pauza | overlay na `game` | Dialog: Wznów, Zakończ |
| Wyniki | `game_over` | Wynik końcowy, Rematch / Menu |
| Statystyki | `stats` | LazyColumn: lista GameRecord, win/loss ratio |
| Ustawienia | `settings` | Slider czułości, picker limitu punktów |

### Orientacja

Wszystkie ekrany: **landscape** (`ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE`).

### Motyw

Ciemny (czarne tło, biała grafika gry). Material3 Dark Theme. Canvas rysuje białą paletką, białą piłką, szarą linią środkową.

---

## 9. Uprawnienia Android

```xml
<uses-permission android:name="android.permission.BLUETOOTH" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" android:minSdkVersion="31" />
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:minSdkVersion="31" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="30" />
```

Runtime request: `BLUETOOTH_CONNECT` + `BLUETOOTH_SCAN` na Android 12+ przy pierwszym uruchomieniu funkcji BT.

---

## 10. Konfiguracja projektu

| Parametr | Wartość |
|:---|:---|
| `minSdk` | 26 (Android 8.0) |
| `targetSdk` | 34 |
| Język | Kotlin |
| UI | Jetpack Compose (BOM latest stable) |
| Nawigacja | `androidx.navigation:navigation-compose` |
| DI | brak (manualne tworzenie zależności w Activity) |
| Async | Kotlin Coroutines + Flow |
| Testy | JUnit4 (unit), Espresso (instrumented) |

---

## 11. Ryzyka i mitygacje

| Ryzyko | Prawdopodobieństwo | Mitygacja |
|:---|:---|:---|
| Wysoka latencja Bluetooth | Średnie | Model autorytarny + interpolacja po stronie klienta |
| Desynchronizacja stanu | Niskie | Host jako single source of truth |
| Różna czułość żyroskopu na różnych urządzeniach | Wysokie | Kalibracja startowa + regulacja czułości przez użytkownika |
| BT Classic API poza głównym wątkiem | Niskie | Dedykowany coroutine na `Dispatchers.IO` |
| Niekompatybilność z Android < 8 | Niskie | `minSdk 26` |
| Utrata połączenia podczas gry | Średnie | Timeout 5 s → czysty powrót do menu |

---

## 12. Iteracje

| Iteracja | Cel | Termin | Plik |
|:---|:---|:---|:---|
| **Iter 1** | Kompletny UI + lokalna fizyka gry (sterowanie dotykiem) | 14–15 IV 2026 | [iter1.md](iter1.md) |
| **Iter 2** | Bluetooth multiplayer + żyroskop | 5–6 V 2026 | [iter2.md](iter2.md) |
| **Iter 3** | Room DB, audio, finalizacja UX | 2–3 VI 2026 | [iter3.md](iter3.md) |

---

## ADR (Architecture Decision Records)

**ADR-1: Bluetooth Classic, nie BLE**
BLE optymalizowane pod sporadyczne pakiety (IoT). Classic RFCOMM daje ciągły dwukierunkowy strumień danych z niższym opóźnieniem dla naszego use case (~15 pakietów/s stale).

**ADR-2: Model autorytarny (host liczy fizykę)**
Alternatywa (każdy liczy fizykę + reconciliation) wymagałaby algorytmu przewidywania i cofania stanu. Dla gry 2-osobowej przez BT model autorytarny jest prostszy i eliminuje split-brain.

**ADR-3: JSON zamiast binarnego protokołu**
Pakiet STATE to ~70 B JSON. Przy 15 pakietach/s = ~1 KB/s — margines BT Classic jest wielokrotnie większy. Zysk debugowalności > koszt rozmiaru pakietu.

**ADR-4: Bez DI framework (Hilt/Koin)**
Projekt jednoosobowy, 3 ekrany z logiką. Manualne tworzenie zależności w `MainActivity` / `Application` jest wystarczające i nie dodaje boilerplate.

**ADR-5: SharedPreferences dla ustawień, nie Room**
Ustawienia to dwa skalarne wartości (sensitivity, scoreLimit). Room byłoby over-engineeringiem. DataStore byłoby właściwym wyborem produkcyjnym, ale dla projektu akademickiego SharedPreferences jest wystarczające.
