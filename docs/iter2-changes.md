# Iter 2 — Summary zmian

## Nowe pliki

### Fundament aplikacji
- **`app/src/main/java/com/example/pong/PongApp.kt`**
  - `Application` subclass rejestrowana w Manifeście
  - Trzyma singleton `BtManager` (lazy init)
  - Dzielony między LobbyHostViewModel, ScanViewModel, GameViewModel

### Warstwa Bluetooth (`bt/`)
- **`bt/BtConnectionState.kt`** — enum: `IDLE | CONNECTING | CONNECTED | ERROR`

- **`bt/BtPacket.kt`** — sealed class dla wszystkich pakietów protokołu:
  - `Hello(version)` — handshake
  - `State(paddleHostX, paddleClientX, ballX, ballY, scoreHost, scoreClient, ts)` — stan gry
  - `Input(paddleX, ts)` — pozycja paletki klienta
  - `Event(name)` — zdarzenia: PAUSE / RESUME / GAME_OVER / POINT
  - `Disconnect` — czysty disconnect
  - JSON ser/deser przez `org.json.JSONObject`; format newline-delimited

- **`bt/BtManager.kt`** — główna logika Bluetooth:
  - `startHosting()` — otwiera `BluetoothServerSocket`, blokuje na `accept()` (Dispatchers.IO)
  - `connectToHost(device)` — łączy jako klient przez RFCOMM
  - Po połączeniu: HELLO handshake (send + expect Hello back)
  - Po handshake: `_connectionState = CONNECTED`
  - Reader loop w osobnej coroutine (Dispatchers.IO)
  - Writer loop drenuje `Channel<BtPacket>`
  - Watchdog: co 1s sprawdza `lastReceivedMs`; po 5s bez pakietów zamyka socket → ERROR
  - `send(packet)` — non-blocking, `trySend` do Channel
  - `stopHosting()` / `close()` — ustawiają IDLE **przed** zamknięciem socketa (zapobiega spurious ERROR)

### Sensor (`sensor/`)
- **`sensor/GyroscopeController.kt`** — `SensorEventListener`:
  - `register()` / `unregister()` — rejestracja `TYPE_GYROSCOPE` z `SENSOR_DELAY_GAME`
  - Kalibracja: pierwsze 30 próbek `values[2]` → średnia = `calibrationOffset`
  - Po kalibracji: `delta = rawZ - offset`, `newX = (x + delta * sensitivity * dt).coerceIn(0, 1-PADDLE_WIDTH)`
  - `sensitivity` czytana z SharedPreferences (domyślnie 3.0)
  - `paddleX: StateFlow<Float>` — emituje aktualną pozycję
  - `hasGyroscope: Boolean` — fallback check

### Repository (`repository/`)
- **`repository/GameRepository.kt`** — koordynator dla sesji BT:
  - **HOST mode**: game loop ~60fps, engine.update(dt), gyro→hostPaddle, odbiera INPUT→clientPaddle, wysyła STATE co 4 klatki (~15Hz), po GAME_OVER wysyła EVENT(GAME_OVER)
  - **CLIENT mode**: brak fizyki, gyro→send INPUT każdą klatkę, odbiera STATE→interpolacja lerp między prev/next stanem (alpha = elapsed/67ms)
  - `events: SharedFlow<GameRepoEvent>` — emituje `GameOver` lub `Disconnected`
  - `stop()` — wysyła DISCONNECT, woła `btManager.close()`, wyrejestrowuje gyro

### Ekrany UI

- **`ui/lobby/LobbyHostViewModel.kt`** — wywołuje `btManager.startHosting()`, obserwuje `connectionState`, anuluje przy `onCleared` jeśli CONNECTING
- **`ui/lobby/LobbyHostScreen.kt`**:
  - Przy wejściu: sprawdza permisje BT → `permLauncher` (Android 12+: BLUETOOTH_CONNECT + BLUETOOTH_SCAN; Android ≤11: ACCESS_FINE_LOCATION)
  - Jeśli BT wyłączony: `ACTION_REQUEST_ENABLE`
  - Spinner "Czekam na gracza..." + nazwa urządzenia BT hosta
  - Przycisk Anuluj → `cancelHosting()` + `popBackStack()`
  - Przy `CONNECTED` → `onConnected()` (nawigacja do `game/HOST`)
  - Przy `ERROR` → `onError()` (powrót do menu)

- **`ui/scan/ScanViewModel.kt`** — skanowanie:
  - `startScan()`: bonded devices + `adapter.startDiscovery()`
  - `BroadcastReceiver` na `ACTION_FOUND` → dodaje do listy (deduplication po address)
  - `connectTo(device)` → `stopScan()` + `btManager.connectToHost(device)`
  - `onCleared()`: stopScan, unregisterReceiver, jeśli CONNECTING → `btManager.close()`

- **`ui/scan/ScanScreen.kt`**:
  - Permisje + enable BT analogicznie do LobbyHostScreen
  - `LazyColumn` z listą urządzeń (nazwa + adres MAC)
  - Kliknięcie → `connectTo(device)`, spinner "Łączenie..."
  - Przy braku urządzeń po 10s: "Nie znaleziono urządzeń" + "Skanuj ponownie"
  - `DisposableEffect` → `stopScan()` przy opuszczeniu ekranu

### Testy jednostkowe

- **`test/bt/BtPacketTest.kt`** — 17 testów:
  - Serializacja każdego typu pakietu
  - Round-trip (toJson → fromJson)
  - Deserialiacja przykładu ze specyfikacji (STATE z design doc)
  - Obsługa błędów: malformed JSON → null, unknown type → null, brakujące pola → null

- **`test/bt/BtManagerProtocolTest.kt`** — 12 testów integracyjnych (mock socket):
  - HELLO handshake — obie strony osiągają stan CONNECTED przez `PipedInputStream`/`PipedOutputStream`
  - STATE od A → odbiór przez B (wszystkie pola: paddleHostX, paddleClientX, ballX, ballY, score, ts)
  - INPUT od B → odbiór przez A (paddleX, ts)
  - EVENT(GAME_OVER), EVENT(PAUSE), EVENT(RESUME) — round-trip
  - DISCONNECT — odbiór przez drugą stronę
  - Malformed JSON — ignorowany, połączenie pozostaje CONNECTED
  - `close()` → stan IDLE (nie ERROR)
  - Watchdog timeout → stan ERROR po braku pakietów (skrócony do 500ms w teście)
  - 5 pakietów STATE w kolejności — wszystkie odebrane w kolejności wysłania
  - Full duplex — A wysyła STATE, B wysyła INPUT jednocześnie

- **`test/sensor/GyroLogicTest.kt`** — 10 testów:
  - Kalibracja: average z próbek, stała wartość
  - Kierunek ruchu: positive delta → prawo, negative → lewo
  - Skalibrowany zero-delta nie rusza paletki
  - Granice: clamp do 0 i 1-PADDLE_WIDTH
  - Skalowanie: wyższa sensitivity → większy displacement, proporcjonalność 1:3

---

## Zmodyfikowane pliki

### `AndroidManifest.xml`
```xml
android:name=".PongApp"   ← dodano do <application>

<!-- Nowe permisje -->
BLUETOOTH (maxSdkVersion=30)
BLUETOOTH_ADMIN (maxSdkVersion=30)
ACCESS_FINE_LOCATION (maxSdkVersion=30)
BLUETOOTH_CONNECT
BLUETOOTH_SCAN (neverForLocation)

<!-- Nowe features -->
android.hardware.bluetooth (required=true)
android.hardware.sensor.gyroscope (required=false)
```

### `navigation/AppNavigation.kt`
- Usunięto: `lobby_placeholder`
- Dodano: `lobby_host` → `LobbyHostScreen(onConnected, onBack, onError)`
- Dodano: `scan_bt` → `ScanScreen(onConnected, onBack, onError)`
- Zmieniono: `menu` → `onNewGame` idzie do `lobby_host`, `onJoin` do `scan_bt`
- Zmieniono: `game/{role}` — dodano parametr `onDisconnected`
- Zmieniono: `game_over` — rematch zawsze startuje LOCAL (nie BT)
- Dodano: `menu?disconnected=true` — wariant menu ze Snackbarem "Połączenie utracone"

### `ui/game/GameViewModel.kt`
- `startGame()` → `startGame(role: String)` — trzy tryby: LOCAL / HOST / CLIENT
- LOCAL: bez zmian (CPU AI, touch controls, bezpośredni GameEngine)
- HOST/CLIENT: tworzy `GyroscopeController` + `GameRepository`, subskrybuje eventy
- `GameNavEvent` — dodano `Disconnected`
- `AtomicBoolean btEventHandled` — guard przed double-event (game-over + późniejszy disconnect)
- `onCleared()` — wywołuje `repo.stop()` jeśli BT game

### `ui/game/GameScreen.kt`
- `onDisconnected: () -> Unit` — nowy parametr, triggerowany przez `GameNavEvent.Disconnected`
- Perspektywa klienta:
  - `displayBallY = if (isClient) 1 - ballY else ballY`
  - `myPaddleX` (dół) = clientPaddleX dla CLIENT, hostPaddleX dla HOST/LOCAL
  - `opponentPaddleX` (góra) — odpowiednio odwrócone
- Touch input aktywny tylko dla `role == "LOCAL"`; HOST/CLIENT używają żyroskopu

### `ui/settings/SettingsViewModel.kt`
- Dodano `_gyroSensitivity: MutableStateFlow<Float>` — odczyt z prefs klucz `"gyro_sensitivity"` (domyślnie 3.0f)
- `setGyroSensitivity(value)` — zaokrągla do 0.5, coerceIn(1.0, 6.0), zapisuje do prefs

### `ui/settings/SettingsScreen.kt`
- Dodano sekcję "Czułość żyroskopu" ze `Slider` (zakres 1.0–6.0, 9 steps = co 0.5)
- Wyświetla bieżącą wartość obok tytułu (np. "3.0")

### `ui/menu/MenuScreen.kt`
- Dodano `showDisconnectedMessage: Boolean = false`
- `SnackbarHostState` + `LaunchedEffect` → pokazuje "Połączenie utracone" gdy true
- Zmieniono `Surface` → `Scaffold` z `SnackbarHost`

### `app/build.gradle.kts`
- Dodano: `testImplementation("org.json:json:20231013")` — potrzebne do unit testów BtPacket (org.json nie jest dostępne w JVM test runner bez tego)
- Dodano: `testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")` — dla `runTest`, `async`, `withTimeout` w testach integracyjnych
- Dodano: `testImplementation("org.mockito:mockito-core:5.11.0")` i `mockito-kotlin:5.3.1` — mock `BluetoothAdapter` w konstruktorze `BtManager` (adapter nieużywany w testach mock-socket)

---

## Wyniki testów
```
48 passed, 0 failed
  GameEngineTest         ×8  (Iter 1, bez zmian)
  BtPacketTest           ×17 (nowe w Iter 2)
  GyroLogicTest          ×10 (nowe w Iter 2)
  BtManagerProtocolTest  ×12 (nowe — mock socket integration tests)
  ExampleUnitTest        ×1  (placeholder)
```

### `bt/BtManager.kt` (refaktor dla testowalności)
- Wyodrębniono `runIo(BluetoothSocket)` → deleguje do `internal runIo(InputStream, OutputStream, closeCallback)` — bez zmiany logiki, jedynie umożliwia wstrzyknięcie strumieni w testach
- Dodano `internal var timeoutMs: Long = 5_000L` — watchdog korzysta z tej zmiennej zamiast stałej; testy ustawiają 500ms dla szybkiego testu timeoutu
- Dodano `internal fun connectForTest(rawIn, rawOut)` — bypass hardware BT dla testów jednostkowych

---

## Znane ograniczenia (świadomie poza zakresem Iter 2)
- Rematch po grze BT startuje LOCAL (nie BT) — wymaga ponownego parowania
- Brak reconnect po rozłączeniu
- Brak Room DB / audio (Iter 3)
- `@SuppressLint("MissingPermission")` — permisje sprawdzane w UI layer (Composable), nie w VM/Manager
