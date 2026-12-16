# Shared test vectors

These files hold what the **Java engine** answers for many inputs. The **JavaScript
engine** (standalone mode, `src/main/resources/static/engine/`) must give exactly the
same answers. If a vector fails in either language, that is a bug.

- **Written by** `ExportVectorsTest.java`, on every `mvnw.cmd test`. Do not edit these files
  by hand. Everything is deterministic (fixed random seed), so the files only change when
  the Java engine's behaviour changes. `git diff` then shows what changed.
- **Read by** the Node tests in `src/test/js/`: run `node --test src/test/js/`.

## Files

| File | What | Format |
|---|---|---|
| `terminals.json` | the terminal ids | `all`: every terminal in `Terminals.all()` order; `sockets`; `s1ChipPins`: the terminal of chip pin 1..16 in S1 |
| `chips.json` | the chip list | exactly what `GET /api/chips` returns |
| `truth-tables.json` | every **combinational** chip, every HIGH/LOW combination of its inputs, plus one row with all inputs FLOAT and one with all inputs CONFLICT | `[{chipId, outputPins, rows}]`. A row is `["pins", "outputs"]`: one letter per pin (pin 1 first) and one letter per output pin (in `outputPins` order). `H` HIGH, `L` LOW, `F` FLOAT, `C` CONFLICT. The power pins are `H` (Vcc) and `L` (GND); output pins are `F` in the input string. |
| `simulator.json` | whole boards, step by step: hand-written scenarios (the `SimulatorTest` / `WiringCheckTest` cases, each sequential chip in use, the clock sources and the 7490/7493 counters) and 25 random boards (which also switch the clock sources) | `[{name, steps: [{request, response}]}]`. `request` is a `POST /api/simulate` body (it already carries the `chipState` / `chipOutputs` of the previous step's response, and a `clocks` map: clock source terminal → HIGH?), `response` is what Java answered. |

Sequential chips (7474, 7476, 7495, 74194, 7490, 7493) have no truth table, because their outputs
depend on their memory. They are covered by the simulator scenarios.

When comparing responses, object key order does not matter, but the **order of
`warnings` does**.
