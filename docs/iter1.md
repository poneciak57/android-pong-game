# Iter 1: Kompletny UI + lokalna fizyka gry

**Termin:** 14–15 kwietnia 2026
**Demo:** Lokalna gra 1v1 na jednym urządzeniu — sterowanie dotykiem (drag paletki), pełne flow ekranów.
**Ref:** [DesignDock.md](DesignDock.md)

---

## Cel iteracji

Postawić kompletny szkielet aplikacji: nawigacja, wszystkie 8 ekranów, działający `GameEngine` z fizyką, rendering na Canvas. Bluetooth i żyroskop są poza zakresem — sterowanie przez dotyk jest tymczasowym placeholderem.

Po zakończeniu tej iteracji można uruchomić pełną grę lokalnie na jednym telefonie.

---

## Struktura plików (nowe)

```
app/src/main/java/com/example/pong/
├── MainActivity.kt                    (modyfikacja: NavHost + orientacja landscape)
├── navigation/
│   └── AppNavigation.kt               (NavController, wszystkie route'y)
├── engine/
│   └── GameEngine.kt                  (fizyka, game loop)
├── ui/
│   ├── menu/
│   │   ├── MenuScreen.kt
│   │   └── MenuViewModel.kt
│   ├── game/
│   │   ├── GameScreen.kt              (Canvas + HUD)
│   │   ├── GameViewModel.kt
│   │   └── PauseDialog.kt
│   ├── gameover/
│   │   ├── GameOverScreen.kt
│   │   └── GameOverViewModel.kt
│   ├── stats/
│   │   ├── StatsScreen.kt
│   │   └── StatsViewModel.kt          (stub — pusty stan, bez DB)
│   ├── settings/
│   │   ├── SettingsScreen.kt
│   │   └── SettingsViewModel.kt       (tylko scoreLimit, bez czułości żyroskopu)
│   └── lobby/
│       └── LobbyPlaceholderScreen.kt  (stub — "BT not implemented yet")
└── model/
    └── GameState.kt                   (data class stanu gry)
```

---

## User Stories

### Story 1: Uruchomienie i nawigacja

**As a** gracz
**I want** zobaczyć menu główne po uruchomieniu aplikacji i móc nawigować do wszystkich sekcji
**So that** wiem co oferuje aplikacja i mogę zacząć grę lokalną

**Acceptance Criteria:**

*Scenariusz 1: Menu główne*
- Given uruchamiam aplikację
- When Activity startuje
- Then widzę ekran Menu z czterema przyciskami: "Nowa gra", "Dołącz do gry", "Statystyki", "Ustawienia"
- And aplikacja jest w orientacji landscape

*Scenariusz 2: Nawigacja do lokalnej gry*
- Given jestem na Menu
- When klikam "Nowa gra"
- Then przechodzę do LobbyPlaceholder z informacją "Bluetooth nie zaimplementowany — kliknij aby zagrać lokalnie"
- When klikam "Graj lokalnie"
- Then przechodzę do GameScreen z role="LOCAL"

*Scenariusz 3: Nawigacja do statystyk i ustawień*
- Given jestem na Menu
- When klikam "Statystyki" lub "Ustawienia"
- Then przechodzę do odpowiedniego ekranu
- And przycisk Back / nawigacja wstecz wraca do Menu

**Definition of Done:**
- [ ] NavHost zdefiniowany z routes: `menu`, `lobby_placeholder`, `game/{role}`, `game_over`, `stats`, `settings`
- [ ] Przyciski Menu nawigują do właściwych ekranów
- [ ] Back stack działa poprawnie (back z każdego ekranu → menu lub poprzedni ekran)
- [ ] Orientacja landscape na wszystkich ekranach

---

### Story 2: Rendering gry na Canvas

**As a** gracz
**I want** widzieć planszę gry z paletkami, piłką i wynikiem
**So that** mam wizualny kontekst rozgrywki

**Acceptance Criteria:**

*Scenariusz 1: Inicjalny render*
- Given wchodzę na GameScreen
- When Canvas jest gotowy
- Then widzę: czarne tło, białą paletkę hosta (dół), białą paletkę klienta/CPU (góra), białą piłkę, szarą linię środkową, wynik "0 : 0" na HUD

*Scenariusz 2: Proporcje*
- Given ekran w landscape 1080×2400 (lub inna rozdzielczość)
- When Canvas renderuje elementy
- Then proporcje paletki i piłki wyglądają poprawnie — elementy są widoczne, nie za małe ani nie wychodzą poza ekran

*Scenariusz 3: Aktualizacja HUD*
- Given trwa gra
- When zmienia się wynik
- Then liczby w HUD aktualizują się na bieżąco

**Definition of Done:**
- [ ] `GameCanvas` composable z `Canvas` renderuje wszystkie elementy
- [ ] Pozycje obliczane z znormalizowanych `[0,1]` × rozmiar Canvas
- [ ] HUD (wynik) wyświetlany jako Text overlay na Canvas
- [ ] 60 FPS — brak widocznych zacięć przy renderingu

---

### Story 3: Fizyka gry (GameEngine)

**As a** gracz
**I want** żeby piłka poruszała się, odbijała i punkty były naliczane poprawnie
**So that** gra jest grywalna i przewidywalna

**Acceptance Criteria:**

*Scenariusz 1: Ruch piłki*
- Given gra trwa
- When każda klatka
- Then piłka przesuwa się zgodnie z `vx * dt`, `vy * dt`
- And piłka odbija się od lewej i prawej ściany (zmiana znaku `vy`)

*Scenariusz 2: Odbicie od paletki*
- Given piłka zbliża się do paletki
- When nakłada się na paletkę (AABB overlap)
- Then `vx` zmienia znak
- And `vy` jest modyfikowane przez `hitOffset * 0.3f` (efekt skrętny)
- And prędkość rośnie o ×1.05, maksymalnie 1.2 j/s

*Scenariusz 3: Punkt*
- Given piłka mija paletkę (wychodzi poza krawędź planszy)
- When `ball.x < 0` lub `ball.x > 1`
- Then odpowiedni licznik rośnie o 1
- And piłka resetuje się do środka z losowym kątem w kierunku strony która straciła punkt
- And emitowany jest event `POINT`

*Scenariusz 4: Koniec gry*
- Given wynik jednego gracza osiąga `scoreLimit` (default 7)
- When `GameEngine.update()` wykrywa warunek wygranej
- Then `GameEngine` emituje event `GAME_OVER` z informacją kto wygrał
- And pętla gry zatrzymuje się

**Definition of Done:**
- [ ] `GameEngine` z metodą `update(dt: Float)` i `StateFlow<GameState>`
- [ ] Wszystkie kolizje działają poprawnie (testy jednostkowe dla collision detection)
- [ ] Piłka nigdy nie "przenika" przez paletkę przy wysokiej prędkości (sweepcast lub clamp)
- [ ] `scoreLimit` parametryzowalny (z Settings)
- [ ] Unit testy: odbicie od ściany, odbicie od paletki, punkt, koniec gry

---

### Story 4: Sterowanie dotykiem (placeholder)

**As a** gracz
**I want** przesuwać swoją paletkę przeciąganiem palca po ekranie
**So that** mogę grać lokalnie zanim żyroskop zostanie zaimplementowany

**Acceptance Criteria:**

*Scenariusz 1: Drag paletki*
- Given jestem na GameScreen
- When przeciągam palec poziomo po dolnej połowie ekranu
- Then moja paletka przesuwa się w tym samym kierunku
- And paletka nie wychodzi poza krawędzie ekranu

*Scenariusz 2: CPU dla drugiej paletki*
- Given grę zaczął jeden gracz lokalnie
- When piłka porusza się
- Then górna paletka (przeciwnik CPU) podąża za piłką z ograniczoną prędkością
- And CPU nie jest nieomylny — można go pokonać

**Definition of Done:**
- [ ] `detectDragGestures` na Canvas obsługuje poziome przeciąganie
- [ ] Paletka hosta śledzi pozycję x palca (znormalizowaną)
- [ ] Prosty AI dla paletki klienta: `paddleClientX += (ball.x - paddleClientX) * 0.05f * dt`
- [ ] Paletki `coerceIn` do `[0f, 1f - PADDLE_WIDTH]`

---

### Story 5: Ekran wyników i rematch

**As a** gracz
**I want** zobaczyć wynik końcowy i mieć możliwość rozegrania kolejnej gry lub powrotu do menu
**So that** flow gry jest kompletny

**Acceptance Criteria:**

*Scenariusz 1: Przejście do wyników*
- Given gra się skończyła (`GAME_OVER` event)
- When GameViewModel odbierze event
- Then nawigacja przechodzi do `game_over`
- And wyświetlony jest wynik (np. "5 : 7"), informacja kto wygrał, przyciski "Zagraj ponownie" i "Menu"

*Scenariusz 2: Rematch*
- Given jestem na GameOverScreen
- When klikam "Zagraj ponownie"
- Then wracam do GameScreen z nową grą (wynik 0:0, piłka w centrum)

*Scenariusz 3: Powrót do menu*
- Given jestem na GameOverScreen
- When klikam "Menu"
- Then back stack jest wyczyszczony i wracam do `menu`

**Definition of Done:**
- [ ] `GameOverScreen` z wynikiem, nazwą zwycięzcy, dwoma przyciskami
- [ ] `GameViewModel` obsługuje event GAME_OVER i triggeruje nawigację
- [ ] Rematch: nawigacja do `game/{role}` z popUpTo (czyszczenie back stack)
- [ ] Powrót do menu: `popUpTo("menu") { inclusive = false }`

---

### Story 6: Ekran ustawień — limit punktów

**As a** gracz
**I want** ustawić limit punktów kończący mecz
**So that** mecz trwa tyle ile chcę

**Acceptance Criteria:**

*Scenariusz 1: Zmiana limitu*
- Given jestem na SettingsScreen
- When przesuwam slider lub wybieram wartość (5, 7, 10, 15)
- Then wartość jest zapisywana w SharedPreferences
- And nowa gra używa tego limitu

*Scenariusz 2: Persystencja*
- Given ustawiłem limit na 10
- When zamykam i ponownie otwieram aplikację
- Then limit nadal wynosi 10

**Definition of Done:**
- [ ] SettingsScreen z Slider lub RadioGroup (wartości: 5, 7, 10, 15)
- [ ] Zapis/odczyt przez SharedPreferences (`"score_limit"`, default 7)
- [ ] `GameEngine` przyjmuje `scoreLimit` w konstruktorze / parametrze `start()`

---

## Out of Scope (Iter 1)

- Bluetooth — LobbyHost i ScanBT to stuby z placeholderem
- Żyroskop — brak, placeholder = touch
- Room DB — StatsScreen wyświetla pusty stan lub hardcoded przykładowe dane
- Audio — brak SoundPool
- Kalibracja żyroskopu

---

## Checklist gotowości (Definition of Done iteracji)

- [ ] Aplikacja kompiluje się i uruchamia na fizycznym urządzeniu i emulatorze
- [ ] Wszystkie 8 ekranów jest osiągalnych przez nawigację
- [ ] Gra lokalna działa end-to-end: menu → gra → wyniki → rematch / menu
- [ ] Unit testy `GameEngine` przechodzą (`./gradlew test`)
- [ ] Orientacja landscape na wszystkich ekranach
- [ ] Brak crashy na minSdk 26 (Android 8.0)
- [ ] Commit z tagiem `iter1-done`
