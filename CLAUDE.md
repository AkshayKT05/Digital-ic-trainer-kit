# CLAUDE.md — Digital IC Trainer Kit Simulator

## Who you're working with
- Developer: **Akshay** (B.Tech CSE student). This is his personal learning project, so explain what you change and why. Keep the code readable and well commented, and don't use clever tricks.
- He chose: **set up the skeleton, then he continues**. Prefer small, reviewable steps over large dumps of code. When a feature is a good learning exercise, scaffold it and leave a clear `TODO` with hints instead of finishing it.
- Tone: friendly but a bit formal.

## What we're building
A desktop **web app** that simulates the **Sastha's "Digital IC Trainer Kit"** used in his college lab.
Reference photo of the real kit: `WhatsApp Image 2026-12-10 at 2.09.58 PM.jpeg` (in this folder). Copy its layout so the app feels familiar.

- Runs **locally**: a Java server on `localhost`, opened in the browser.
- **Phone support is deferred.** Don't do mobile/PWA work yet, but avoid choices that block it later (e.g. keep the UI usable with click-click instead of drag-only, and keep the board in a scalable SVG).

## Tech stack (decided)
| Layer | Choice |
|---|---|
| Backend / simulation engine | **Java 17+, Spring Boot 3.5.0, Maven** (Maven wrapper `mvnw` / `mvnw.cmd` is included so only a JDK is needed) |
| Frontend board | Plain **HTML + CSS + JavaScript + SVG**, served as static files by Spring Boot from `src/main/resources/static/`. No npm/build step for now. |
| Tests | JUnit 5 (`spring-boot-starter-test`) |

Dev machine is **Windows** (VS Code). Commands:
```
mvnw.cmd spring-boot:run      # start the app → http://localhost:8080
mvnw.cmd test                 # run tests
```

## Project layout (as built in step 1)
```
pom.xml
mvnw, mvnw.cmd, .mvn/wrapper/   // wrapper of type "bin": maven-wrapper.jar MUST stay committed
.gitignore, .gitattributes      // mvnw keeps LF endings, *.cmd keeps CRLF
src/main/java/com/akshay/trainerkit/
  TrainerKitApplication.java
  engine/                       // pure Java, no Spring imports
    Level.java            // enum LOW, HIGH, FLOAT, CONFLICT; readsAsHighTtl() = TTL rule
    Chip.java             // abstract: id, name, pinCount, vccPin, gndPin, getOutputPins(), evaluate(Level[] pins)
    QuadGateChip.java     // 4-gate 2-input chips; STANDARD_LAYOUT and NOR_7402_LAYOUT
    SequentialChip.java   // base for chips with memory: evaluate() only READS memory; update() handles clock edges + async inputs
    ChipState.java        // record(chipId, memory, lastClock): flip-flop memory that round-trips via the browser
    chips/IC7400, IC7402, IC7404, IC7408, IC7432, IC7486   // gates
    chips/IC7483                                           // 4-bit adder (Vcc 5, GND 12)
    chips/IC74151, IC74153, IC74138, IC74139               // mux 8:1, dual mux 4:1, decoder 3:8, dual decoder 2:4
    chips/IC7474, IC7476                                   // D flip-flop (+ve edge), JK flip-flop (-ve edge; Vcc 5, GND 13)
    chips/IC7495, IC74194                                  // shift registers
    ChipLibrary.java      // id -> Supplier<Chip> (one new instance per socket); standard() registers all ICs
    Terminals.java        // all terminal IDs + terminalForChipPin() (the ONLY pin→terminal mapping)
    UnionFind.java        // nets
    Simulator.java        // nets, drivers, propagation loop, warnings
    SimulationResult.java // record(levels, warnings, chipState)
  api/
    SimulationController.java  // GET /api/chips, POST /api/simulate
    dto/ChipInfo, SimulateRequest, SimulateResponse (records)
src/main/resources/static/
  index.html, style.css, app.js  // app.js is an ES module, sections numbered 1–7
src/test/java/com/akshay/trainerkit/
  engine/chips/IC74xxTest + ChipTestSupport  // one truth-table test per IC
  engine/SimulatorTest                       // power, float, conflict, chaining, oscillation, bad input
  api/SimulationControllerTest               // JSON shape via MockMvc
```

To add a new IC: write the class in `engine/chips/`, add one line to `ChipLibrary.standard()`, add a truth-table test. The frontend picks it up automatically from `/api/chips`.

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
- Later: `CLK`, `MCLK.H`, `MCLK.L`, `PULSE.H`, `PULSE.L`, `SEG1.8/4/2/1`, `SEG2.8/4/2/1`

**Chip pin → socket terminal mapping:** chip pin *n* sits on terminal *n*. A 14-pin chip uses terminals 1–14, and 15–16 are unused. (Verify this against the real kit in the lab. If it differs, change it in one place only.)

## Simulation rules (engine)
1. **Nets**: wires join terminals. Build nets with union-find over the wire list.
2. **Drivers**: power rails, input switches and chip output pins. A net with no driver = `FLOAT`. Two drivers that disagree = `CONFLICT` (report a warning; it would be a short on real hardware).
3. **Chip powering**: a chip only works if its Vcc pin's net is HIGH **and** its GND pin's net is LOW (7400-series: Vcc = 14 and GND = 7 for 14-pin chips; Vcc = 16 and GND = 8 for most 16-pin chips). Unpowered chip → outputs don't drive, plus a warning like "S1 (7408) is not powered — connect pin 14 to +5V and pin 7 to GND".
4. **TTL behaviour**: a floating input reads as **HIGH**.
5. **Propagation**: repeat (evaluate all chips → recompute nets) until nothing changes. Stop after ~100 iterations and warn "circuit is oscillating".
6. **Sequential chips** (7474, 7476, 7495, 74194…) extend `SequentialChip`. The simulator first settles the circuit (sequential chips only *show* their memory), then calls `update()` on every powered sequential chip with the same settled levels (so a shared clock switches them all at once), then settles again; repeat until no memory changes (max 100 rounds → warning). This makes ripple counters work. Edges are found by comparing each clock pin with `lastClock` from the previous request.

## REST API (stateless — the browser holds the board state)
- `GET /api/chips` → `[{ "id":"7408", "name":"Quad 2-input AND", "pinCount":14, "vccPin":14, "gndPin":7 }]`
- `POST /api/simulate`
  - request: `{ "sockets": {"S1":"7408","S2":null,...}, "switches": [true,false,...16], "wires": [["IN1","S1.P1"], ...] }`
  - response: `{ "levels": {"S1.P3":"HIGH","OUT1":"HIGH",...}, "warnings": ["..."] }`
- `chipState` (socket → `{chipId, memory, lastClock}`) is returned in every response and sent back in the next request (still stateless). State whose `chipId` doesn't match the socket's chip is ignored. The browser sends requests **one at a time through a promise queue** in `app.js`, so each one carries the previous reply's memory and quick clock toggles are not lost.

## IC pinouts for phase 1 (14-pin, Vcc = 14, GND = 7)
- **7400 NAND / 7408 AND / 7432 OR / 7486 XOR**: (1,2→3), (4,5→6), (9,10→8), (12,13→11)
- **7402 NOR** (different layout!): (2,3→1), (5,6→4), (8,9→10), (11,12→13)
- **7404 NOT (hex)**: 1→2, 3→4, 5→6, 9→8, 11→10, 13→12
Always double-check against the datasheet. Every IC must have a truth-table unit test.

## Frontend behaviour
- Draw the board as one scalable SVG (`viewBox`) laid out like the photo: switches on the left, the 4 sockets in the middle, output LEDs on the right, and the clock and 7-segment section at the bottom.
- **Wiring**: click a terminal (it gets highlighted), then click another to make a wire. Click a wire to delete it. Press Esc to cancel. Cycle the wire colours. Draw wires as slightly sagging curves.
- Each socket has a dropdown to choose an IC (filled from `/api/chips`), or "empty".
- After **every** change, `POST /api/simulate`. Then update the LEDs and colour the terminals (HIGH = red, LOW = dark, FLOAT = grey, CONFLICT = blinking orange). Show the warnings in a panel.
- Buttons: Clear wires, Save (download the board as JSON), Load (upload JSON).

## Roadmap
1. ✅ **Skeleton** (done 2026-12-10): pom + wrapper, app class, `Level`, `Chip`, `Simulator`, the 6 gate ICs with tests, `/api/chips` and `/api/simulate`, and a board with switches, 4 sockets, LEDs and click-to-wire. 18 tests pass.
2. Save/load, warnings panel, undo, a simple wiring check. ← next. A basic warnings panel and "Clear wires" already exist; **Save/Load are TODO stubs in `app.js` for Akshay to write** (hints are in the comments). Don't implement them unless he asks.
3. Clocks (manual, pulse, generator with frequency) and sequential ICs. **Done:** engine support, 7474, 7476, 7495, 74194 (clock them with an input switch for now). Still to do: the clock terminals on the board, and the 7490/7493 counters.
4. 7-segment displays (BCD input; add a 7447 decoder IC).
5. Extras: automatic truth table, preset lab experiments (half adder, full adder, mux, counters).
6. Later: phone support (PWA, or move the engine to the client) and packaging.

## Known issues and gotchas
- **Apostrophe in the folder path** ("Akshay's stuff") breaks the default "only-script" `mvnw.cmd`. That's why the wrapper is the `bin` type (`mvn -N wrapper:wrapper -Dtype=bin`). Don't regenerate it with the default type.
- **Synchronous updates**: all chips are evaluated at once from the previous net levels. A cross-coupled NAND/NOR latch (SR latch) can therefore flip back and forth and trigger the "oscillating" warning instead of settling. Fix before phase 3/5 (e.g. evaluate one gate at a time and update nets immediately).
- Click-wiring was only checked by rendering the page, not by an automated click test.
- The `Mockito is currently self-attaching` / dynamic agent warnings during `mvnw.cmd test` are harmless noise from `spring-boot-starter-test`.

## Git / GitHub
- Remote: https://github.com/AkshayKT05/Digital-ic-trainer-kit (branch `main`).
- Commit or push only when Akshay asks. Run `mvnw.cmd test` before committing.

## Conventions
- Java: one public class per file, `camelCase` methods, `PascalCase` classes, Javadoc on public engine classes. No Lombok (keep it explicit for learning).
- JS: plain ES modules, no frameworks. `const`/`let`, never `var`.
- Keep the engine free of Spring imports (pure Java) so it can be tested and reused on its own.
- Run `mvnw.cmd test` before saying something works.
