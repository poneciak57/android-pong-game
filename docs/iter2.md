# Iter 2: Bluetooth Multiplayer + Żyroskop

**Termin:** 5–6 maja 2026
**Demo:** Gra na 2 realnych telefonach przez Bluetooth — sterowanie żyroskopem.
**Warunek wejścia:** Iter 1 ukończona i zatwierdzona (`iter1-done`).
**Ref:** [DesignDock.md](DesignDock.md)

---

## Cel iteracji

Zastąpić placeholdery BT i żyroskopu z Iter 1 pełną implementacją. Po tej iteracji dwóch graczy na dwóch osobnych telefonach może zagrać pełną grę przez Bluetooth, sterując żyroskopem.

Sterowanie dotykiem pozostaje jako fallback (dla emulatora / testów), ale żyroskop jest domyślny.

---

## Struktura plików (nowe / zmienione)

```
app/src/main/java/com/example/pong/
├── bt/
│   ├── BluetoothManager.kt            (RFCOMM host/client, packet I/O)
│   ├── BtPacket.kt                    (sealed class typów pakietów)
│   └── BtConnectionState.kt           (enum: IDLE, CONNECTING, CONNECTED, ERROR)
├── sensor/
│   └── GyroscopeController.kt         (SensorEventListener, kalibracja, delta)
├── repository/
│   └── GameRepository.kt              (koordynacja BT + sensor + engine)
├── ui/
│   ├── lobby/
│   │   ├── LobbyHostScreen.kt         (zastępuje placeholder)
│   │   └── LobbyHostViewModel.kt
│   ├── scan/
│   │   ├── ScanScreen.kt              (zastępuje placeholder)
│   │   └── ScanViewModel.kt
│   ├── game/
│   │   ├── GameScreen.kt              (modyfikacja: BT mode + żyroskop)
│   │   └── GameViewModel.kt           (modyfikacja: obsługa BT events)
│   └── settings/
│       ├── SettingsScreen.kt          (modyfikacja: slider czułości żyroskopu)
│       └── SettingsViewModel.kt       (modyfikacja: sensitivity)
└── MainActivity.kt                    (modyfikacja: BT permission request)
```

---

## User Stories

### Story 1: Host tworzy sesję Bluetooth

**As a** gracz, który chce zorganizować grę
**I want** stworzyć sesję Bluetooth i poczekać aż drugi gracz się połączy
**So that** mogę zainicjować grę multiplayer bez ręcznego parowania

**Acceptance Criteria:**

*Scenariusz 1: Start nasłuchiwania*
- Given jestem na Menu i mam włączony Bluetooth
- When klikam "Nowa gra"
- Then przechodzę do LobbyHostScreen
- And widzę nazwę / adres BT mojego urządzenia oraz spinner "Czekam na gracza..."
- And `BluetoothManager.startHosting()` wywołuje `BluetoothServerSocket.accept()` na `Dispatchers.IO`

*Scenariusz 2: Połączenie gracza*
- Given jestem na LobbyHostScreen i nasłuchuję
- When drugi gracz połączy się z moim urządzeniem
- Then `accept()` zwraca `BluetoothSocket`
- And wysyłam `HELLO` pakiet z `version=1`
- And po odebraniu `HELLO` od klienta automatycznie przechodzę do `game/HOST`

*Scenariusz 3: Bluetooth wyłączony*
- Given Bluetooth jest wyłączony
- When klikam "Nowa gra"
- Then widzę dialog z prośbą o włączenie Bluetooth
- And po odrzuceniu wracam do Menu z komunikatem błędu

*Scenariusz 4: Anulowanie oczekiwania*
- Given jestem na LobbyHostScreen
- When klikam "Anuluj"
- Then `BluetoothServerSocket` jest zamykany
- And wracam do Menu

**Definition of Done:**
- [ ] `LobbyHostScreen` z nazwą BT i spinnerem
- [ ] `BluetoothManager.startHosting()` na Dispatchers.IO, emituje `BtConnectionState`
- [ ] Handshake HELLO po połączeniu
- [ ] Automatyczna nawigacja do `game/HOST` po sukcesie
- [ ] Runtime permission request dla `BLUETOOTH_CONNECT` na Android 12+
- [ ] Anulowanie czyści socket

---

### Story 2: Klient skanuje i dołącza do sesji

**As a** gracz, który chce dołączyć do istniejącej gry
**I want** zobaczyć listę dostępnych urządzeń Bluetooth i dołączyć jednym kliknięciem
**So that** mogę dołączyć do sesji hosta bez znajomości adresu MAC

**Acceptance Criteria:**

*Scenariusz 1: Skanowanie*
- Given klikam "Dołącz do gry" na Menu
- When przechodzę do ScanScreen
- Then widzę listę wykrytych urządzeń BT w zasięgu (nazwa + adres MAC)
- And lista aktualizuje się w czasie rzeczywistym przez `BluetoothAdapter.startDiscovery()`

*Scenariusz 2: Połączenie*
- Given widzę urządzenie hosta na liście
- When klikam jego nazwę
- Then `BluetoothSocket.connect()` jest wywoływane (Dispatchers.IO)
- And widzę spinner "Łączenie..."
- And po sukcesie wymieniam HELLO pakiet
- And przechodzę do `game/CLIENT`

*Scenariusz 3: Błąd połączenia*
- Given próbuję połączyć się z urządzeniem
- When połączenie się nie udaje (timeout, odmowa)
- Then widzę komunikat błędu
- And mogę spróbować ponownie lub wrócić do Menu

*Scenariusz 4: Brak urządzeń*
- Given skanowanie trwa 10 s bez wykrycia urządzeń
- Then widzę komunikat "Nie znaleziono urządzeń" z przyciskiem "Skanuj ponownie"

**Definition of Done:**
- [ ] `ScanScreen` z `LazyColumn` urządzeń
- [ ] `BluetoothAdapter.startDiscovery()` z BroadcastReceiver (`ACTION_FOUND`)
- [ ] Spinner podczas łączenia, komunikat błędu przy niepowodzeniu
- [ ] `BluetoothManager.connectToHost(device)` na Dispatchers.IO
- [ ] Discovery zatrzymywane po połączeniu lub wyjściu z ekranu
- [ ] Runtime permission `BLUETOOTH_SCAN` na Android 12+

---

### Story 3: Synchronizacja stanu gry przez Bluetooth

**As a** klient
**I want** widzieć aktualny stan gry synchronizowany z hostem
**So that** obaj gracze grają "tę samą grę" mimo że każdy ma własny telefon

**Acceptance Criteria:**

*Scenariusz 1: Wysyłanie STATE (host)*
- Given gra trwa i jestem hostem
- When mija co 4 klatki (~67ms)
- Then wysyłam pakiet `STATE` z aktualnymi pozycjami paletki hosta, paletki klienta, piłki i wynikiem

*Scenariusz 2: Odbieranie STATE (klient)*
- Given jestem klientem i odbieram pakiet STATE
- When `BluetoothManager` parsuje JSON
- Then `GameViewModel` aktualizuje `GameState` ze stanu ze STATE pakietu
- And Canvas renderuje zaktualizowany stan

*Scenariusz 3: Interpolacja klienta*
- Given klient odbiera STATE co ~67ms
- When Canvas renderuje w 60 FPS
- Then pozycje interpolowane są między dwoma ostatnio odebranymi stanami → brak widocznych skoków
- And interpolacja jest liniowa (`lerp(prev, next, alpha)`) gdzie `alpha = elapsedSinceLastState / 67ms`

*Scenariusz 4: Wysyłanie INPUT (klient)*
- Given jestem klientem i ruszam telefonem
- When żyroskop odczytuje deltę
- Then co każdą klatkę wysyłam pakiet `INPUT` z moją aktualną pozycją paletki
- And host aktualizuje `paddleClientX` przed następnym `GameEngine.update()`

**Definition of Done:**
- [ ] `BluetoothManager` ma osobny loop reader (coroutine) i writer (channel)
- [ ] Serializer/deserializer dla `BtPacket` (kotlinx.serialization lub ręczny JSON)
- [ ] Host: STATE wysyłany co 4 klatki via `SendChannel<BtPacket>`
- [ ] Klient: interpolacja z `lerp()` między stanami
- [ ] Klient: INPUT wysyłany każdą klatkę
- [ ] Test integracyjny (lokalny mock socket): host wysyła STATE, klient odbiera i interpoluje

---

### Story 4: Sterowanie żyroskopem

**As a** gracz
**I want** sterować paletką przez pochylenie telefonu w lewo/prawo
**So that** sterowanie jest intuicyjne i fizyczne

**Acceptance Criteria:**

*Scenariusz 1: Ruch paletki*
- Given gra trwa i trzymam telefon w landscape
- When pochylam telefon w prawo
- Then moja paletka przesuwa się w prawo z prędkością proporcjonalną do kąta pochylenia
- And paletka nie wychodzi poza krawędzie ekranu

*Scenariusz 2: Kalibracja*
- Given wchodzę do GameScreen (BT game)
- When GameScreen jest gotowy (przez 30 pierwszych próbek sensora)
- Then kalibracja jest obliczona automatycznie (średnia z 30 odczytów `values[2]`)
- And wyzerowana pozycja odpowiada naturalnemu trzymaniu telefonu

*Scenariusz 3: Czułość*
- Given ustawiłem czułość na 5.0 w Settings
- When poruszam telefonem
- Then paletka reaguje wyraźniej niż przy domyślnej czułości 3.0

*Scenariusz 4: Fallback do dotyku*
- Given urządzenie nie ma żyroskopu lub gra jest lokalna (role=LOCAL)
- Then sterowanie dotykiem z Iter 1 jest aktywne

**Definition of Done:**
- [ ] `GyroscopeController` implementuje `SensorEventListener`, emituje `paddleX: Float` via StateFlow
- [ ] Kalibracja: 30 próbek przy starcie, `calibrationOffset` obliczony
- [ ] `sensitivity` odczytana z SharedPreferences, domyślnie 3.0
- [ ] `coerceIn(0f, 1f - PADDLE_WIDTH)` na obliczonej pozycji
- [ ] Fallback: jeśli `Sensor.TYPE_GYROSCOPE == null` → touch control
- [ ] `unregisterListener()` w `onPause()` / `onStop()` aktywności

---

### Story 5: Ustawienia — czułość żyroskopu

**As a** gracz
**I want** dostosować czułość sterowania żyroskopem
**So that** gra jest komfortowa dla mojego stylu trzymania telefonu

**Acceptance Criteria:**

*Scenariusz 1: Zmiana czułości*
- Given jestem na SettingsScreen
- When przesuwam slider "Czułość" (zakres 1.0–6.0, krok 0.5)
- Then wartość jest wyświetlana obok slidera
- And jest zapisywana w SharedPreferences jako `"gyro_sensitivity"`

*Scenariusz 2: Persystencja i użycie*
- Given ustawiłem czułość na 4.5
- When uruchamiam nową grę
- Then `GyroscopeController` używa czułości 4.5

**Definition of Done:**
- [ ] Slider w SettingsScreen dla czułości (1.0–6.0)
- [ ] Zapis `"gyro_sensitivity"` w SharedPreferences
- [ ] `GyroscopeController` odczytuje czułość przy inicjalizacji

---

### Story 6: Obsługa rozłączenia

**As a** gracz
**I want** być poinformowany o zerwaniu połączenia i automatycznie wrócić do menu
**So that** aplikacja nie zawiesza się i mogę zacząć nową grę

**Acceptance Criteria:**

*Scenariusz 1: Rozłączenie podczas gry*
- Given trwa gra przez BT
- When połączenie zostaje zerwane (drugorzędny telefon wyłącza się, BT wyłączone)
- Then po max 5 sekundach `BluetoothManager` wykrywa timeout
- And emitowany jest `BtConnectionState.ERROR`
- And nawigacja wraca do `menu` z komunikatem "Połączenie utracone"

*Scenariusz 2: Czysty disconnect*
- Given jestem na GameOverScreen lub PauseScreen
- When klikam "Zakończ grę" / "Menu"
- Then wysyłam pakiet `DISCONNECT`
- And zamykam `BluetoothSocket`
- And wracam do menu

**Definition of Done:**
- [ ] `BluetoothManager` ma timeout 5 s na brak pakietów → emituje ERROR state
- [ ] `GameViewModel` obserwuje `BtConnectionState`, nawiguje do menu przy ERROR
- [ ] Snackbar z komunikatem "Połączenie utracone" po powrocie do menu
- [ ] `BluetoothSocket.close()` w `finally` bloku reader/writer coroutine
- [ ] Pakiet `DISCONNECT` wysyłany przed czystym zamknięciem

---

## Konfiguracja Manifestu (zmiany)

```xml
<!-- Dodać do AndroidManifest.xml -->
<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="30" />

<uses-feature android:name="android.hardware.bluetooth" android:required="true" />
<uses-feature android:name="android.hardware.sensor.gyroscope" android:required="false" />
```

---

## Out of Scope (Iter 2)

- Room DB — StatsScreen nadal stub
- Audio (SoundPool)
- Reconnect po rozłączeniu
- BLE (zostajemy na Classic RFCOMM)

---

## Checklist gotowości (Definition of Done iteracji)

- [ ] Gra działa end-to-end na 2 realnych telefonach przez Bluetooth
- [ ] Sterowanie żyroskopem działa na obu urządzeniach
- [ ] Kalibracja działa automatycznie
- [ ] Rozłączenie → powrót do menu (bez crasha)
- [ ] Permissions obsłużone poprawnie na Android 12+ i Android 11
- [ ] Brak memory leak (sensor odrejestrowany w onPause/onStop)
- [ ] Brak ANR — wszystkie operacje BT na Dispatchers.IO
- [ ] Commit z tagiem `iter2-done`
