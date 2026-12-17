# CLAUDE.md — Seventy4 (Digital IC Trainer Kit Simulator)

## Who you're working with
- Developer: **Akshay** (B.Tech CSE student). This is his personal learning project, so explain what you change and why. Keep the code readable and well commented, and don't use clever tricks.
- He chose: **set up the skeleton, then he continues**. Prefer small, reviewable steps over large dumps of code. When a feature is a good learning exercise, scaffold it and leave a clear `TODO` with hints instead of finishing it.
- Tone: friendly but a bit formal.

## What we're building
**App name: Seventy4** (chosen by Akshay on 2026-12-16, after the 74xx chips the kit uses). Use it for the page `<title>`, the board's title panel, the PWA manifest, the iPhone home-screen title and the GitHub Pages site. Tagline: "Digital IC Trainer Kit simulator". The GitHub repo was renamed to `Seventy4` on 2026-12-16 (formerly `Digital-ic-trainer-kit`; GitHub redirects the old URL). GitHub Pages URL: https://akshaykt05.github.io/Seventy4/

A desktop **web app** that simulates the **Sastha's "Digital IC Trainer Kit"** used in his college lab.
Reference photo of the real kit: `WhatsApp Image 2026-12-10 at 2.09.58 PM.jpeg` (in this folder). Copy its layout so the app feels familiar.

- Runs **locally**. Today: a Java server on `localhost`, opened in the browser. Target: **standalone mode**, an installed app with no server to start (roadmap step 3, see "Standalone mode (Option 3)").
- **Phone support is deferred.** Don't do mobile/touch work yet, but avoid choices that block it later (e.g. keep the UI usable with click-click instead of drag-only, and keep the board in a scalable SVG). PWA work is allowed only as part of standalone mode.

## Tech stack (decided)
| Layer | Choice |
|---|---|
| Backend / simulation engine | **Java 17+, Spring Boot 3.5.0, Maven** (Maven wrapper `mvnw` / `mvnw.cmd` is included so only a JDK is needed) |
| Frontend board | Plain **HTML + CSS + JavaScript + SVG**, served as static files by Spring Boot from `src/main/resources/static/`. No npm/build step for now. |
| Tests | JUnit 5 (`spring-boot-starter-test`) |

Dev machine is **Windows** (VS Code). Commands:
```
mvnw.cmd spring-boot:run      # start the app → http://localhost:8080
mvnw.cmd test                 # run tests (also rewrites src/test/resources/vectors/)
node --test src/test/js/      # JS engine against the shared vectors (run mvnw.cmd test first)
```
The page opens with the JS engine by default ("engine: in the browser" in the toolbar). Add `?engine=remote` to use the Java engine in Spring Boot instead.

## Project layout (as built in step 1)
```
pom.xml
mvnw, mvnw.cmd, .mvn/wrapper/   // wrapper of type "bin": maven-wrapper.jar MUST stay committed
.gitignore, .gitattributes      // mvnw keeps LF endings, *.cmd keeps CRLF
src/main/java/com/akshay/trainerkit/
  TrainerKitApplication.java
  WebConfig.java                // serves .webmanifest as application/manifest+json
  engine/                       // pure Java, no Spring imports
    Level.java            // enum LOW, HIGH, FLOAT, CONFLICT; readsAsHighTtl() = TTL rule
    Chip.java             // abstract: id, name, pinCount, vccPin, gndPin, getOutputPins(), evaluate(Level[] pins), getPinLabels()
    QuadGateChip.java     // 4-gate 2-input chips; STANDARD_LAYOUT and NOR_7402_LAYOUT
    SequentialChip.java   // base for chips with memory: evaluate() only READS memory; update() handles clock edges + async inputs
    ChipState.java        // record(chipId, memory, lastClock): flip-flop memory that round-trips via the browser
    chips/IC7400, IC7402, IC7404, IC7408, IC7432, IC7486   // gates
    chips/IC7483                                           // 4-bit adder (Vcc 5, GND 12)
    chips/IC74151, IC74153, IC74138, IC74139               // mux 8:1, dual mux 4:1, decoder 3:8, dual decoder 2:4
    chips/IC7474, IC7476                                   // D flip-flop (+ve edge), JK flip-flop (-ve edge; Vcc 5, GND 13)
    chips/IC7495, IC74194                                  // shift registers
    chips/IC7490, IC7493                                   // decade / 4-bit counters (Vcc 5, GND 10; count on falling edges)
    ChipLibrary.java      // id -> Supplier<Chip> (one new instance per socket); standard() registers all ICs
    Terminals.java        // all terminal IDs + terminalForChipPin() (the ONLY pin→terminal mapping)
    UnionFind.java        // nets
    Simulator.java        // nets, drivers, propagation loop, warnings
    SimulationResult.java // record(levels, warnings, chipState)
    WiringCheck.java      // static wiring warnings ("Wiring: ..."), called by Simulator
  api/
    SimulationController.java  // GET /api/chips, POST /api/simulate
    dto/ChipInfo, SimulateRequest, SimulateResponse (records)
src/main/resources/static/
  index.html, style.css, app.js  // app.js is an ES module, sections numbered 1–7
  engine/                        // JS port of the engine (standalone mode), one file per Java class:
    level.js, union-find.js, terminals.js, chip.js, quad-gate-chip.js, sequential-chip.js,
    chips/ic7400.js … ic74194.js, chip-library.js, wiring-check.js, simulator.js
    local-engine.js              // port of SimulationController: listChips(), simulate(request)
  manifest.webmanifest, service-worker.js, icons/ (icon.svg + 180/192/512 PNG)  // PWA
src/test/java/com/akshay/trainerkit/
  engine/chips/IC74xxTest + ChipTestSupport  // one truth-table test per IC
  engine/SimulatorTest                       // power, float, conflict, chaining, oscillation, bad input
  engine/WiringCheckTest                     // two drivers, reversed power, undriven wires
  api/SimulationControllerTest               // JSON shape via MockMvc
  vectors/ExportVectorsTest                  // writes the shared vectors (see below)
src/test/resources/vectors/      // terminals, chips, truth-tables, simulator .json + README.md (format)
src/test/js/                     // Node tests of the JS engine: basics, chips, simulator, pwa (*.test.mjs)
```

To add a new IC: write the class in `engine/chips/` (including its datasheet `PIN_LABELS`, pin 1 first, "/" = active LOW), add one line to `ChipLibrary.standard()`, add a truth-table test. `ChipLibraryTest` checks the labels of every chip. The frontend picks it up automatically from `/api/chips`.

## The real kit (what the board must contain)
- **Digital Input**: 16 toggle switches, each with a terminal and an indicator LED.
- **Digital O/P**: 16 terminals, each with a red LED.
- **4 ZIF IC sockets**: each has 16 numbered terminals (1–8 on one row, 9–16 on the other, counting anticlockwise like a DIP) plus its own **+5V** and **GND** terminal. As drawn (copied from the photo): top row reads 8…1 left to right, bottom row 9…16, GND on the left, +5V on the right, chip notch on the right (pin-1 side).
- **Manual clock**: HIGH and LOW pulse buttons (debounced single pulse).
- **Pulse generator**: HIGH/LOW outputs.
- **Clock generator**: frequency knob and a LOW/HIGH range switch.
- **Two 7-segment displays** with BCD inputs labelled 8, 4, 2, 1.
- Fixed power supply terminals (+5V, GND). The breadboard is **out of scope** for v1.

## Terminal naming (use these IDs everywhere — frontend and backend)
- `IN1`..`IN16`: input switch terminals (they drive their net)
- `OUT1`..`OUT16`: output LED terminals (they only read)
- `S1.P1`..`S4.P16`: socket terminals
- `S1.VCC`..`S4.VCC`, `S1.GND`..`S4.GND`, `VCC`, `GND`: power rails. All VCC terminals are the same net (HIGH), and all GND terminals are the same net (LOW).
- Clock sources (built 2026-12-16): `CLK` (clock generator), `MCLK.H` / `MCLK.L` (manual clock: HIGH pulse / LOW pulse), `PULSE.H` / `PULSE.L` (pulse generator, inverted pair). They are drivers like the input switches: the browser sends their level in the request's `clocks` field (terminal → boolean); a missing one sits at its idle level (`.L` ones HIGH, the others LOW, `Simulator.clockIdleLevel`). In `Terminals.all()` they come last.
- Later: `SEG1.8/4/2/1`, `SEG2.8/4/2/1`

**Chip pin → socket terminal mapping:** chip pin *n* sits on terminal *n*. A 14-pin chip uses terminals 1–14, and 15–16 are unused. (Verify this against the real kit in the lab. If it differs, change it in one place only.)

## Simulation rules (engine)
1. **Nets**: wires join terminals. Build nets with union-find over the wire list.
2. **Drivers**: power rails, input switches and chip output pins. A net with no driver = `FLOAT`. Two drivers that disagree = `CONFLICT` (report a warning; it would be a short on real hardware).
3. **Chip powering**: a chip only works if its Vcc pin's net is HIGH **and** its GND pin's net is LOW (7400-series: Vcc = 14 and GND = 7 for 14-pin chips; Vcc = 16 and GND = 8 for most 16-pin chips). Unpowered chip → outputs don't drive, plus a warning like "S1 (7408) is not powered — connect pin 14 to +5V and pin 7 to GND".
4. **TTL behaviour**: a floating input reads as **HIGH**.
5. **Propagation**: one output pin at a time (S1 first, lowest pin first): evaluate the chip with the current nets and, if the pin changed, recompute the nets immediately. Repeat passes until a pass changes nothing. Stop after ~100 passes and warn "circuit is oscillating". (One-at-a-time is what lets a cross-coupled SR latch settle.)
6. **Sequential chips** (7474, 7476, 7495, 74194…) extend `SequentialChip`. The simulator first settles the circuit (sequential chips only *show* their memory), then calls `update()` on every powered sequential chip with the same settled levels (so a shared clock switches them all at once), then settles again; repeat until no memory changes (max 100 rounds → warning). This makes ripple counters work. Edges are found by comparing each clock pin with `lastClock` from the previous request.

## REST API (stateless — the browser holds the board state)
- `GET /api/chips` → `[{ "id":"7408", "name":"Quad 2-input AND", "pinCount":14, "vccPin":14, "gndPin":7, "pinLabels":["1A","1B","1Y",...], "outputPins":[3,6,8,11] }]`
- `POST /api/simulate`
  - request: `{ "sockets": {"S1":"7408","S2":null,...}, "switches": [true,false,...16], "wires": [["IN1","S1.P1"], ...] }`
  - response: `{ "levels": {"S1.P3":"HIGH","OUT1":"HIGH",...}, "warnings": ["..."] }`
- `chipState` (socket → `{chipId, memory, lastClock}`) is returned in every response and sent back in the next request (still stateless). State whose `chipId` doesn't match the socket's chip is ignored. The browser sends requests **one at a time through a promise queue** in `app.js`, so each one carries the previous reply's memory and quick clock toggles are not lost.
- `chipOutputs` (terminal → level each chip output pin drove) travels the same way. Settling starts from it, so a latch built from gates (e.g. an SR latch from a 7400) remembers its value between requests. Only HIGH/LOW values on output pins of the chips placed now are used.

## IC pinouts for phase 1 (14-pin, Vcc = 14, GND = 7)
- **7400 NAND / 7408 AND / 7432 OR / 7486 XOR**: (1,2→3), (4,5→6), (9,10→8), (12,13→11)
- **7402 NOR** (different layout!): (2,3→1), (5,6→4), (8,9→10), (11,12→13)
- **7404 NOT (hex)**: 1→2, 3→4, 5→6, 9→8, 11→10, 13→12
Always double-check against the datasheet. Every IC must have a truth-table unit test.

## Frontend behaviour
- Draw the board as one scalable SVG (`viewBox`) laid out like the photo (portrait): switches on the left, the 4 sockets in the middle, output LEDs on the right, and the clock and 7-segment section at the bottom. **Look at the photo carefully, including which way its text reads**, before changing any layout.
- **Wiring**: click a terminal (it gets highlighted), then click another to make a wire. Click a wire to delete it. Press Esc to cancel. Cycle the wire colours. Draw wires as slightly sagging curves.
- Each socket has a dropdown to choose an IC (filled from `/api/chips`), or "empty".
- After **every** change, `POST /api/simulate`. Then update the LEDs and colour the terminals (HIGH = red, LOW = dark, FLOAT = grey, CONFLICT = blinking orange). Show the warnings in a panel.
- Buttons: Rotate (portrait ⇄ landscape), Clear wires, Save (download the board as JSON), Load (upload JSON).
- **Orientation**: Rotating redraws the board (nothing is drawn rotated, so text stays upright). The choice is kept in `localStorage`. Portrait = the photo as taken.
- **Landscape** (redone 2026-12-16 in `drawLandscapeBoard()`, viewBox 1400 × 875; checked with headless Chrome screenshots in both orientations, with wires added before rotating). Each orientation has its own `drawPortraitBoard()` / `drawLandscapeBoard()`, and both share small helpers (`drawSwitch`, `drawPowerTerminal`, `makeChipGroup`, `addSocketSelect`, `socketColour`, `drawSevenSegmentPlaceholder(x,y,w,h)`, `drawTitlePanel(x,y,w,h)`). `drawSwitch()` stores each lever's on/off y in `switchLevers`, so `renderSwitch()` works in both layouts. The layout rules below are what it implements:
  The photo was taken sideways: the kit's printed text ("SASTHA'S", "DIGITAL IC TRAINER KIT", pin numbers, GND/+5V) reads sideways, so the kit's real upright view is the photo turned 90° **anticlockwise**. Landscape must match that:
  - **DIGITAL O/P along the top** (OUT1 left → OUT16 right; per column from the top: LED, terminal, number). Fixed power supply top-left.
  - **DIGITAL INPUT along the bottom** (IN1 left → IN16 right; per column from the top: LED, terminal, switch, number).
  - **S1 S2 S3 S4 side by side in one row in the middle, each socket upright ("portrait IC")**: notch at the top, pins 1→8 down the left column, pins 16→9 down the right column (i.e. 9 at the bottom right), +5V at the top, GND at the bottom, pin numbers outside the columns. This is exactly what the portrait socket becomes when turned anticlockwise.
  - The rest goes around them: from the photo, manual clock and pulse generator on the left, clock generator and 7-segment display on the right, breadboard placeholder between the sockets and the outputs (or skip it, it's not in v1).
  - As built: power supply top-left, title panel top-right, pulse generator and manual clock down the left, 7-segment and clock generator down the right, no breadboard in landscape. Input/output columns are 64 apart, centred on x = 700 (`landscapeColumnX(i)`).
- **Pin diagram** (side panel): shows the selected socket's IC (selected by choosing an IC or clicking a chip; its socket outline turns yellow). Datasheet view, notch up, pin 1 top left. Pin colours are live levels; outputs are orange; "/" labels get a bar (active LOW).

## Roadmap
1. ✅ **Skeleton** (done 2026-12-10): pom + wrapper, app class, `Level`, `Chip`, `Simulator`, the 6 gate ICs with tests, `/api/chips` and `/api/simulate`, and a board with switches, 4 sockets, LEDs and click-to-wire. 18 tests pass.
2. ✅ **Save/load, warnings panel, undo, a simple wiring check** (done 2026-12-16; checked in headless Chrome, 22 scripted checks incl. a 7474 through Undo and Load, in both orientations).
   - **Save** downloads `state` as `board.json`. **Load** (`loadBoard()` → `onFileChosen()`) reads it back; `checkSavedBoard()` refuses bad files (not JSON, unknown IC, wire to an unknown terminal) with an alert and leaves the board alone.
   - **Undo** (button + Ctrl+Z, max 50 steps): `rememberForUndo()` is called just *before* every change (switch, wire add/delete, Clear wires, IC change, Load). Undo and Load both go through `applyBoard()`. The chip memory (`chipState`/`chipOutputs`) is copied and restored *inside the simulation queue*, so undoing a clock edge gives the flip-flop its old memory without a fake edge.
   - **Wiring check**: `engine/WiringCheck.java` (tests in `WiringCheckTest`), called at the end of `Simulator.simulate()`; its warnings start with "Wiring:". It reports two drivers on one net even while they agree (skipped if the net is already CONFLICT), reversed chip power, and wired nets that nothing drives. **Port it to JS in step 3** (`wiring-check.js`).
3. **Standalone mode (no server)**: **moved up on 2026-12-16 (Akshay's choice)**, so the app becomes a real installable app, like https://arjunkannan475-bit.github.io/Overloadlog/ (a static, offline-first PWA on GitHub Pages: no backend, data stays in the browser). Port the engine to JavaScript so the app runs without starting Spring Boot. See "Standalone mode (Option 3)" below. Do this right after step 2.
4. ✅ **Clocks and counters** (done 2026-12-16, both engines; checked in headless Chrome on both engines).
   - Engine: the five clock source terminals (see "Terminal naming") and the `clocks` request field; `WiringCheck` names them ("CLK (clock generator)"). New ICs **7490** (decade) and **7493** (4-bit binary): two sections (÷2 on CKA→QA, ÷5 / ÷8 on CKB→QB..QD), falling edge, async R0 (and R9 on the 7490, which wins). Tests `IC7490Test`, `IC7493Test`; 5 new vector scenarios.
   - Board (`app.js` section 5b, panels drawn by `drawManualClock` / `drawPulseGenerator` / `drawClockGenerator` in both layouts, sized by fractions of the panel): manual clock = 2 yellow push buttons, one 250 ms pulse per click (clicks during a pulse are ignored = debounced); pulse generator = fixed 1 Hz square wave with LEDs; clock generator = range switch LOW 0.5–5 Hz / HIGH 5–20 Hz plus a log-scale slider (`state.clockGen` = { knob 0..100, range }, saved in files and the auto-save, not undone). A tick only simulates if the clock terminal is wired. Real kits run at kHz; capped so every LED change can be watched. **To verify in the lab:** whether the real pulse generator is a free-running clock (as built) or a single-pulse source.
   - Realistic gotchas (documented in the help panel): floating R0/R9 pins read HIGH (7490 shows 9 or 0); plugging a LOW clock into a floating (HIGH) clock input of a powered chip is a falling edge = an extra count. So: wire first, +5V last.
   - Still to do from the old step 4: nothing. (7-segment is step 5.)
5. 7-segment displays (BCD input; add a 7447 decoder IC).
6. Later: phone support. Once step 3 is done, the installable PWA also works on phones, so the remaining work is mostly touch UI (tap-tap wiring, pinch-zoom). Landscape is already done (Rotate button).

## Standalone mode (Option 3): run like a real app, no server
**Goal:** Akshay double-clicks an icon and the board opens in its own window. No terminal, no `mvnw.cmd spring-boot:run`, and it works offline.
**Model to copy:** https://arjunkannan475-bit.github.io/Overloadlog/: static files on GitHub Pages, all logic in the browser, add-to-home-screen, offline-first, and the user's data never leaves the browser.

**Approach:** run the simulation in the browser by porting the engine to JavaScript. The app then becomes static files that are installed as a **PWA** (Progressive Web App).

### Plan
**Progress (2026-12-16):** items 1–6 are ✅ done; 1–5 are live at https://akshaykt05.github.io/Seventy4/ (item 6 goes live with the next push).
- Items 1–3: the whole engine is ported, `app.js` has the seam, and all vectors pass in both languages. Checked in headless Chrome with the static files served by a plain file server (no Spring Boot): the 23 step-2 browser checks pass on both engines.
- Item 4 (PWA): icon = a small black 14-pin IC with "IC" on the board green (Akshay approved it; source `icons/icon.svg`, PNGs 180/192/512 rendered from it with headless Chrome). `manifest.webmanifest` (name "Seventy4 — Digital IC Trainer", short_name "Seventy4"), `service-worker.js` (cache `seventy4-v1`; **network first, cache as fallback**, so online users always get the newest files and offline uses the cache; `/api/` is never cached), iPhone meta tags in `index.html`, registration at the end of `app.js`. `src/test/js/pwa.test.mjs` fails if `PRECACHE` misses a file in `static/` (so a new chip file must be added there too) or the manifest points at a missing icon. `WebConfig.java` makes Spring Boot send `.webmanifest` as `application/manifest+json`. Checked in headless Chrome under a `/Digital-ic-trainer-kit/` sub-path like Pages: Chrome reports no installability errors, all 34 files are cached, and with the server stopped the page reloads and simulates offline.
- Item 5: `.github/workflows/pages.yml` runs `mvn -B test` (the runner's own Maven: the wrapper's download from Maven Central failed once and broke a run), checks the committed vectors are up to date, runs `node --test src/test/js/`, then publishes `src/main/resources/static/`. **One-time manual step for Akshay:** GitHub → repo Settings → Pages → Source: "GitHub Actions" (no `gh` CLI on this machine). Site: https://akshaykt05.github.io/Seventy4/ (repo renamed 2026-12-16)
- Port notes: `ExportVectorsTest` writes 17 hand-written scenarios (every `SimulatorTest`/`WiringCheckTest` case, a latch, each sequential chip, two 7474s sharing a clock) plus 25 random boards (seed 20261216). The scenario tests were mutation-checked: breaking latch memory or the shared-clock rule in `simulator.js` makes them fail.
- Found while porting: `Simulator.startingDrivers()` looped over `getOutputPins()` unsorted, and `Set.of(...)` iterates in a random order per JVM, so "Short circuit" warning text could vary between runs. Fixed with a `TreeSet` (both engines now sort output pins everywhere).

1. **Port the engine to JS** in `src/main/resources/static/engine/`, mirroring the Java classes one-to-one: `level.js`, `chip.js`, `quad-gate-chip.js`, `sequential-chip.js`, `chips/ic7400.js` …, `chip-library.js`, `terminals.js`, `union-find.js`, `wiring-check.js`, `simulator.js`. Keep the same names, the same terminal IDs and the same propagation and sequential rules, so the two engines behave identically. Plain ES modules, no frameworks.
2. **Put one seam in `app.js`**: an `engine` object with `listChips()` and `simulate(request)` that returns the same JSON shape as `/api/simulate`.
   - `localEngine`: calls the JS engine directly. This is the **default** in standalone mode.
   - `remoteEngine`: today's `fetch` calls to Spring Boot. Keep it for comparing results while porting.
   - Choose with `?engine=remote` in the URL. The rest of `app.js` must not know which engine is in use.
3. **Keep both engines honest with shared test vectors**: a Java test exports the truth tables and `SimulatorTest` cases to `src/test/resources/vectors/*.json`. A Node test (`node --test`, no npm packages needed) runs the same vectors against the JS engine. If a vector fails in either language, that's a bug. Run both before saying the port works.
4. **Make it a PWA**: `manifest.webmanifest` (name "Seventy4 — Digital IC Trainer", short_name "Seventy4", 192 px and 512 px icons, `display: standalone`, `start_url: "./"`, `scope: "./"`, theme colour = the board green) plus a small `service-worker.js` that caches every static file, so it works offline. Bump the cache name on every release so updates reach installed copies.
   - **iPhone/iPad home screen** (Safari ignores parts of the manifest), in `index.html`: `<meta name="apple-mobile-web-app-capable" content="yes">`, `<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">`, `<meta name="apple-mobile-web-app-title" content="Seventy4">`, `<link rel="apple-touch-icon" href="icons/icon-180.png">` (180 px), plus `<meta name="theme-color">` and a proper `<meta name="viewport">`.
   - Use **relative paths** everywhere (`./app.js`, not `/app.js`), because GitHub Pages serves the app from `/<repo-name>/`, not from the root.
5. **Host for free on GitHub Pages** from the existing repo (a GitHub Actions workflow publishes `src/main/resources/static/`). Akshay opens the link once in Chrome/Edge and clicks **Install**. After that it has its own window, Start menu entry and desktop icon, and it runs offline. On iPhone: Safari → Share → Add to Home Screen. On Android: Chrome → Install app.
6. ✅ **Auto-save in the browser** (done 2026-12-16): `scheduleAutoSave()` runs after every successful simulation (at most every 500 ms; flushed on `pagehide`) and stores `state` as JSON under `seventy4.board.v1`. At start-up `restoreAutoSave()` runs it through `checkSavedBoard()` + `applyBoard()` (a broken save → empty board, logged). "New board" asks (`confirm`), is undoable, and replaces the save. Save/Load to a file stays. Checked in headless Chrome across reloads, including a deliberately broken save. Original plan: after every change, save the current board (`state`: sockets, switches, wires, chip memory) to `localStorage` under one key, e.g. `seventy4.board.v1`, and restore it on startup. Wrap reads and writes in `try/catch` and fall back to an empty board if the saved data is missing or broken. Keep the version number in the key so the format can change later. Save/Load to a JSON file stays as the way to keep several circuits or share one. A "New board" button clears both the board and the auto-save (ask before clearing).

### Gotchas
- Opening `index.html` by double-clicking (`file://`) does **not** work with ES modules (the browser blocks them). Use the installed PWA. For local testing use any static server, or keep using Spring Boot, which still serves the same files.
- Java stays as the reference engine and for the tests. Don't delete it, and keep the two engines in sync: when a new IC is added, add it in **both** languages, plus a vector.
- Port in small steps (Level/UnionFind/Terminals → gate chips → Simulator → sequential chips) and run the vectors after each step.
- **Node.js v26.15.0 (LTS) is installed** (2026-12-16, via `winget install OpenJS.NodeJS.LTS`; Akshay chose Node over a `tests.html` page). Use it for the `node --test` vector tests. A shell opened before the install may not have it on PATH yet: then call `"C:\Program Files\nodejs\node.exe"` directly.
- This is a good learning exercise, so explain how the Java and JS differ (records → plain objects, `Supplier<Chip>` → factory functions, enums → frozen objects) instead of silently translating.

## Session status (2026-12-16)
- **Live since 2026-12-16:** https://akshaykt05.github.io/Seventy4/ (run 49790118575 on `0158f11`: all tests and the deploy passed). Checked on the live site in headless Chrome: the 23 step-2 browser checks pass, the service worker is active and caches all 34 files. Earlier runs failed only because Pages was not on yet, then because `mvnw` could not download Maven (fixed: the workflow uses `mvn`).
- Pushed `b4a3857` (auto-save, clocks, 7490/7493). Its first deploy failed on GitHub's side; the re-run (attempt 2) succeeded. Checked 2026-12-17: all 36 live files are identical to that commit, and auto-save, undo, save/load, the 7493 on CLK, the manual clock, installing and offline use all work on the live site.
- **LinkedIn launch (2026-12-17):** README.md and `docs/screenshots/` are committed. `docs/linkedin-post.md` (final text, shot list, checklist, GitHub "About" values) stays **local only**, by Akshay's choice: do not commit it. Left for Akshay: record the video, fill in "About", post.
- **Next task:** step 5: two 7-segment displays (terminals `SEG1.8/4/2/1`, `SEG2.8/4/2/1`, BCD in) and the 7447 BCD-to-7-segment decoder, in both engines with vectors. The 7490 from step 4 can then drive a display.
- Browser test scripts (scratchpad, not in the repo) find LEDs by `data-terminal` (e.g. `.led[data-terminal="OUT1"]`), and start with "New board" because auto-save restores the previous board.
- Headless-Chrome check: no `chromium-cli` on this machine. Drive Chrome over the DevTools protocol from PowerShell (`--headless=new --remote-debugging-port=…`, a `ClientWebSocket`, `Runtime.evaluate`, `Page.captureScreenshot`, `Browser.setDownloadBehavior` for downloads). The `python` command points at the Microsoft Store stub and sometimes fails, so don't rely on it.

## LinkedIn launch (task for Claude Code, added 2026-12-17)
Akshay wants to post Seventy4 on LinkedIn and say openly that it is **vibe coded** (built with Claude Code). **Claude Code prepares everything below. Akshay posts it himself**: never log in to or post on LinkedIn, and never push without asking (every push redeploys the live site).

### Tasks
1. **Check the facts first.** Count the ICs in `ChipLibrary.standard()` and list the features that are actually live on https://akshaykt05.github.io/Seventy4/. Fix the numbers and feature list in the drafts below to match. Never claim unbuilt features (7-segment display, phone touch UI) as done; they go under "next". As of 2026-12-17 there are 17 ICs (incl. the 7490/7493 counters), and the clock panel (manual clock, pulse generator, clock generator) and auto-save are built.
0. **Before anything else, make sure the live site is current.** The deploy for `b4a3857` failed (see Session status), so the live site may not have the clocks, counters or auto-save yet. Ask Akshay to re-run the failed job in the Actions tab, or push again, then open the live site and check the new features are there. The post must describe what is actually live.
2. **README.md** (repo root; there isn't one yet):
   - Title "Seventy4", a one-line tagline, the live link at the top, a screenshot.
   - What it is (the lab kit it copies), a feature list, how to use it (pick IC → wire → flip switches), and how to install it as an app (Chrome/Edge "Install"; iPhone Share → Add to Home Screen).
   - Tech stack, how to run locally (`mvnw.cmd spring-boot:run`) and the tests (`mvnw.cmd test`, `node --test src/test/js/`).
   - A clear **"Built with AI"** section: vibe coded with Claude Code. Akshay came up with the idea, designed it from the lab kit, decided the features and tested it; Claude Code wrote most of the code. Also say that he's now learning the codebase.
   - A "Next" list (7-segment display with a 7447 decoder, phone touch UI).
3. **Screenshots** with headless Chrome (same DevTools method as before), saved in `docs/screenshots/`. Small PNGs, referenced from the README by relative path:
   - `landscape-half-adder.png`: a half adder (7486 + 7408) wired, with at least one output LED lit.
   - `portrait.png`: the board in portrait.
   - `pin-diagram.png`: the pin-diagram panel open.
4. **Demo video. Akshay records this himself**, because it looks better from a real screen. Write a 30-second shot list in `docs/linkedin-post.md`: open the app, drop in a 7486 and a 7408, wire a half adder, flip the switches, the LEDs light; then (optional) a 7493 on the clock generator counting on the LEDs; rotate to landscape. Record it with Snipping Tool (**Win + Shift + R**).
5. **`docs/linkedin-post.md`:** the final post text (both versions below, corrected by task 1), the shot list, and a posting checklist:
   - Attach the video or screenshots.
   - Paste the text, with the links in the post.
   - Post on a weekday around 9–11 AM.
   - Afterwards: Profile → Add section → Projects → Seventy4; pin the post under Featured.
   - Before posting, open the live link once to make sure it works.
6. **GitHub repo "About"** (gear icon on the repo page): description "Digital IC Trainer Kit simulator, an installable offline web app", website = the live link, topics `digital-electronics`, `logic-simulator`, `java`, `spring-boot`, `pwa`, `vibe-coding`. There's no `gh` CLI on this machine, so give Akshay these values to paste himself.
7. Commit the README, screenshots and `docs/linkedin-post.md` only when Akshay says so, after both test suites pass.

### Draft A: story + honest (preferred)
```
In our digital design lab, we wire circuits on a Digital IC Trainer Kit: toggle switches, LEDs, ZIF sockets and a bunch of 74xx chips. Outside the lab, there's no way to practise.

So I built one. Meet Seventy4, a Digital IC Trainer Kit simulator that runs in your browser 🔌

What it does:
• 16 input switches, 16 output LEDs and 4 IC sockets, laid out like the real kit
• 17 ICs: logic gates, adder, mux/decoders, flip-flops, shift registers and counters
• Manual clock, pulse generator and an adjustable clock generator
• Click-to-wire, with warnings for short circuits and unpowered chips
• Live pin diagrams, save/load, undo, auto-save, portrait and landscape layouts
• Installable as an app and works fully offline

Full disclosure: this project is vibe coded. I built it with Claude Code, an AI coding assistant. I came up with the idea, designed it from a photo of our lab kit, decided the features and tested it. The AI wrote most of the code: a Java + Spring Boot engine, a JavaScript version for offline use, and tests that check both give the same results.

Now I'm going through the code to understand every part of it. Next up: a 7-segment display and phone support.

Try it here: https://akshaykt05.github.io/Seventy4/
Code: https://github.com/AkshayKT05/Seventy4

Feedback welcome, especially from anyone who's spent hours debugging a breadboard 😄

#DigitalElectronics #VibeCoding #Java #WebDevelopment #ComputerScience #StudentProject
```

### Draft B: short
```
I vibe coded a Digital IC Trainer Kit. 🔌

Seventy4 is a browser version of the kit we use in our digital design lab: switches, LEDs, clocks, 4 IC sockets and 17 real 74xx chips. Wire up a half adder, a flip-flop or a counter, and watch the LEDs respond. It installs like an app and works offline.

Built with Claude Code (AI-assisted). I handled the idea, the design and the testing; the AI wrote most of the code. Next step: understanding all of it, then a 7-segment display.

▶ Try it: https://akshaykt05.github.io/Seventy4/
💻 Code: https://github.com/AkshayKT05/Seventy4

#VibeCoding #DigitalElectronics #StudentProject #Java
```

## Known issues and gotchas
- **Apostrophe in the folder path** ("Akshay's stuff") breaks the default "only-script" `mvnw.cmd`. That's why the wrapper is the `bin` type (`mvn -N wrapper:wrapper -Dtype=bin`). Don't regenerate it with the default type.
- Click-wiring is checked by a scripted browser test (dispatched clicks on the `.terminal-hit` circles over DevTools), not by a test in the repo.
- The `Mockito is currently self-attaching` / dynamic agent warnings during `mvnw.cmd test` are harmless noise from `spring-boot-starter-test`.

## Git / GitHub
- Remote: https://github.com/AkshayKT05/Seventy4 (branch `main`; renamed from `Digital-ic-trainer-kit` on 2026-12-16, local `origin` updated). Pages will be served from `/Seventy4/`, so keep all paths relative.
- Commit or push only when Akshay asks. Run `mvnw.cmd test` before committing.

## Conventions
- Java: one public class per file, `camelCase` methods, `PascalCase` classes, Javadoc on public engine classes. No Lombok (keep it explicit for learning).
- JS: plain ES modules, no frameworks. `const`/`let`, never `var`.
- Keep the engine free of Spring imports (pure Java) so it can be tested and reused on its own.
- Run `mvnw.cmd test` before saying something works.
