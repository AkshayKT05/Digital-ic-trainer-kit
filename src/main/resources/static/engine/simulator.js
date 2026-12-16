// =====================================================================
// simulator.js: port of Simulator.java
//
// Java → JavaScript:
//   - The private records PlacedChip and Settled become plain objects:
//     { socket, chip } and { chipDrivers, netLevels, stable }.
//   - Java's overloads simulate(3 args) / simulate(4) / simulate(5) collapse into one
//     function: arguments you leave out are simply `undefined`, which we treat like null.
//   - `instanceof SequentialChip` works the same in JavaScript.
//   - Java's null ("no level") becomes `undefined` here, which is what Map.get() returns
//     for a missing key.
//   - Maps from the request/response (sockets, chipState, chipOutputs) are plain JSON
//     objects; maps we build ourselves are JavaScript Maps (they keep insertion order,
//     like LinkedHashMap).
// =====================================================================

import { Level, levelOf } from './level.js';
import { SequentialChip } from './sequential-chip.js';
import * as Terminals from './terminals.js';
import { UnionFind } from './union-find.js';
import { checkWiring, sortedPins } from './wiring-check.js';

/** After this many passes without settling we give up and warn. */
export const MAX_ITERATIONS = 100;

/** After this many rounds of clock edges we give up and warn. */
export const MAX_CLOCK_ROUNDS = 100;

/**
 * The simulation engine: turns a board (chips, switches, wires) into the level on every
 * terminal. See Simulator.java for the full explanation of the four stages:
 * nets (union-find), drivers, propagation one output pin at a time, and clock edges.
 *
 * Stateless: flip-flop memory (chipState) and the previous chip outputs (chipOutputs)
 * come in with the request and go back out with the result.
 */
export class Simulator {
  constructor(library) {
    this.library = library;
  }

  /**
   * Simulates one board.
   * @param {Object<string, string|null>} sockets socket → chip id. May be null.
   * @param {boolean[]} switches index 0 = IN1. May be null.
   * @param {string[][]} wires each wire is [terminalA, terminalB]. May be null.
   * @param {Object} chipState socket → { chipId, memory, lastClock }. May be null.
   * @param {Object<string, string>} chipOutputs terminal → level. May be null.
   * @param {Object<string, boolean>} clocks clock source terminal → HIGH right now?
   *        A missing one sits at its idle level (see clockIdleLevel). May be null.
   * @returns {{levels, warnings, chipState, chipOutputs}} plain objects, like the JSON
   *          response of POST /api/simulate
   */
  simulate(sockets, switches, wires, chipState, chipOutputs, clocks) {
    const warnings = [];

    // ---- 1. Build the nets -----------------------------------------------------------------
    const nets = new UnionFind(Terminals.all());
    for (const socket of Terminals.sockets()) {
      nets.union(Terminals.VCC, Terminals.socketVcc(socket));
      nets.union(Terminals.GND, Terminals.socketGnd(socket));
    }
    if (wires) {
      for (const wire of wires) {
        addWire(nets, wire, warnings);
      }
    }

    // ---- 2. Fixed drivers: power rails, switches and clock sources -------------------------
    const fixedDrivers = new Map();
    fixedDrivers.set(Terminals.VCC, Level.HIGH);
    fixedDrivers.set(Terminals.GND, Level.LOW);
    for (let i = 1; i <= Terminals.SWITCH_COUNT; i++) {
      const on = Array.isArray(switches) && switches[i - 1] === true;
      fixedDrivers.set(Terminals.input(i), levelOf(on));
    }
    // The clock sources drive their net too, at the level the browser sent (or idle).
    for (const clock of Terminals.clockSources()) {
      const high = clocks ? clocks[clock] : undefined;
      fixedDrivers.set(clock, typeof high === 'boolean' ? levelOf(high) : clockIdleLevel(clock));
    }

    // ---- 3. Put chips in their sockets (and restore flip-flop memory) ----------------------
    const placed = this.placeChips(sockets, chipState, warnings);

    // ---- 4. Settle the circuit ---------------------------------------------------------------
    let settled = settle(placed, nets, fixedDrivers, startingDrivers(placed, chipOutputs));
    let everOscillated = !settled.stable;

    // ---- 5. Clock edges: let flip-flops react, then settle again, until quiet --------------
    let clocksQuiet = false;
    for (let round = 0; round < MAX_CLOCK_ROUNDS; round++) {
      // Every chip reads the same settled levels before any of them changes, so flip-flops
      // that share a clock all switch at the same moment, like real hardware.
      let anyMemoryChanged = false;
      for (const p of placed) {
        if (p.chip instanceof SequentialChip && isPowered(p, nets, settled.netLevels)) {
          const changed = p.chip.update(readPins(p, nets, settled.netLevels));
          anyMemoryChanged = anyMemoryChanged || changed;
        }
      }
      if (!anyMemoryChanged) {
        clocksQuiet = true;
        break;
      }
      settled = settle(placed, nets, fixedDrivers, settled.chipDrivers);
      everOscillated = everOscillated || !settled.stable;
    }
    if (everOscillated) {
      warnings.push(`The circuit is oscillating (it did not settle after ${MAX_ITERATIONS} `
        + 'steps). Check for feedback loops.');
    }
    if (!clocksQuiet) {
      warnings.push(`The flip-flops kept changing after ${MAX_CLOCK_ROUNDS} clock rounds. `
        + 'Is a flip-flop clocking itself?');
    }
    const { chipDrivers, netLevels } = settled;

    // ---- 6. Warnings about the final state ---------------------------------------------------
    for (const p of placed) {
      if (!isPowered(p, nets, netLevels)) {
        const c = p.chip;
        warnings.push(`${p.socket} (${c.getId()}) is not powered — connect pin ${c.getVccPin()} `
          + `to +5V and pin ${c.getGndPin()} to GND`);
      }
    }
    addConflictWarnings(nets, fixedDrivers, chipDrivers, netLevels, warnings);

    // The wiring check looks at how things are wired, not at the levels.
    const chipsBySocket = new Map(placed.map((p) => [p.socket, p.chip]));
    warnings.push(...checkWiring(nets, chipsBySocket, netLevels));

    // ---- 7. Level of every terminal = level of its net ---------------------------------------
    const levels = {};
    for (const terminal of Terminals.all()) {
      levels[terminal] = netLevels.get(nets.find(terminal)) ?? Level.FLOAT;
    }

    // ---- 8. Hand the flip-flop memory back to the browser ------------------------------------
    const newChipState = {};
    for (const p of placed) {
      if (p.chip instanceof SequentialChip) {
        newChipState[p.socket] = p.chip.saveState();
      }
    }
    return {
      levels,
      warnings,
      chipState: newChipState,
      chipOutputs: Object.fromEntries(chipDrivers),
    };
  }

  /** Creates a chip object for every filled socket and restores any saved memory. */
  placeChips(sockets, chipState, warnings) {
    const placed = [];
    if (!sockets) {
      return placed;
    }
    for (const [socket, chipId] of Object.entries(sockets)) {
      if (chipId === null || chipId === undefined || String(chipId).trim() === '') {
        continue; // empty socket
      }
      if (!Terminals.sockets().includes(socket)) {
        warnings.push(`Unknown socket '${socket}' was ignored`);
        continue;
      }
      if (!this.library.contains(chipId)) {
        warnings.push(`${socket}: unknown chip '${chipId}' was ignored`);
        continue;
      }
      const chip = this.library.create(chipId);
      if (chip.getPinCount() > Terminals.TERMINALS_PER_SOCKET) {
        warnings.push(`${socket}: chip ${chipId} has too many pins for this socket`);
        continue;
      }
      if (chip instanceof SequentialChip && chipState) {
        chip.loadState(chipState[socket]);
      }
      placed.push({ socket, chip });
    }
    return placed;
  }
}

/**
 * The level of a clock source when nobody is using it: the ".L" outputs (MCLK.L, PULSE.L)
 * are the inverted ones and rest HIGH; CLK, MCLK.H and PULSE.H rest LOW.
 */
export function clockIdleLevel(clock) {
  return clock.endsWith('.L') ? Level.HIGH : Level.LOW;
}

/**
 * Brings the circuit to a steady state, one output pin at a time (S1 first, lowest pin
 * first). If a pin's value changes, the nets are updated straight away, so the next gate
 * already sees it. Passes repeat until one changes nothing (settled) or MAX_ITERATIONS
 * passes are used up (oscillating). This is what lets a cross-coupled SR latch settle.
 * Sequential chips only SHOW their memory here; they do not change it.
 */
function settle(placed, nets, fixedDrivers, startDrivers) {
  const chipDrivers = new Map(startDrivers);
  let netLevels = computeNetLevels(nets, fixedDrivers, chipDrivers);

  for (let pass = 0; pass < MAX_ITERATIONS; pass++) {
    let anyChange = false;
    for (const p of placed) {
      for (const pin of sortedPins(p.chip.getOutputPins())) {
        const terminal = Terminals.terminalForChipPin(p.socket, pin);

        // What should this pin drive right now? An unpowered chip drives nothing.
        let newLevel;
        if (isPowered(p, nets, netLevels)) {
          newLevel = p.chip.evaluate(readPins(p, nets, netLevels)).get(pin);
        }

        if (newLevel !== chipDrivers.get(terminal)) {
          if (newLevel === undefined) {
            chipDrivers.delete(terminal);
          } else {
            chipDrivers.set(terminal, newLevel);
          }
          // Update the nets now, so the next gate sees this change.
          netLevels = computeNetLevels(nets, fixedDrivers, chipDrivers);
          anyChange = true;
        }
      }
    }
    if (!anyChange) {
      return { chipDrivers, netLevels, stable: true };
    }
  }
  return { chipDrivers, netLevels, stable: false };
}

/**
 * The chip outputs to start settling from: the previous result's outputs, but only for
 * output pins of the chips placed now, and only real logic levels.
 */
function startingDrivers(placed, chipOutputs) {
  const start = new Map();
  if (!chipOutputs) {
    return start;
  }
  for (const p of placed) {
    for (const pin of sortedPins(p.chip.getOutputPins())) {
      const terminal = Terminals.terminalForChipPin(p.socket, pin);
      const previous = chipOutputs[terminal];
      if (previous === Level.HIGH || previous === Level.LOW) {
        start.set(terminal, previous);
      }
    }
  }
  return start;
}

/** Validates one wire and joins its two terminals into the same net. */
function addWire(nets, wire, warnings) {
  if (!Array.isArray(wire) || wire.length !== 2 || wire[0] == null || wire[1] == null) {
    warnings.push(`Ignored a malformed wire: ${javaListText(wire)}`);
    return;
  }
  const [a, b] = wire;
  if (!nets.contains(a) || !nets.contains(b)) {
    const unknown = nets.contains(a) ? b : a;
    warnings.push(`Ignored wire ${a} – ${b}: unknown terminal '${unknown}'`);
    return;
  }
  nets.union(a, b);
}

/** Writes a value the way Java's List.toString() does, e.g. [IN1, null], so warnings match. */
function javaListText(value) {
  if (!Array.isArray(value)) {
    return String(value); // null → "null"
  }
  return `[${value.map((v) => String(v)).join(', ')}]`;
}

/**
 * Works out the level of every net from its drivers.
 * @returns {Map<string, string>} net representative → level. Nets with no driver are missing (FLOAT).
 */
function computeNetLevels(nets, fixedDrivers, chipDrivers) {
  const netLevels = new Map();
  addDrivers(nets, fixedDrivers, netLevels);
  addDrivers(nets, chipDrivers, netLevels);
  return netLevels;
}

function addDrivers(nets, drivers, netLevels) {
  for (const [terminal, level] of drivers) {
    const net = nets.find(terminal);
    const existing = netLevels.get(net);
    if (existing === undefined) {
      netLevels.set(net, level);           // first driver on this net
    } else if (existing !== level) {
      netLevels.set(net, Level.CONFLICT);  // two drivers disagree
    }
  }
}

/** Level on the net that a terminal belongs to. */
function levelOfTerminal(terminal, nets, netLevels) {
  return netLevels.get(nets.find(terminal)) ?? Level.FLOAT;
}

/** A chip works only if its Vcc pin is HIGH and its GND pin is LOW. */
function isPowered(p, nets, netLevels) {
  const vcc = Terminals.terminalForChipPin(p.socket, p.chip.getVccPin());
  const gnd = Terminals.terminalForChipPin(p.socket, p.chip.getGndPin());
  return levelOfTerminal(vcc, nets, netLevels) === Level.HIGH
    && levelOfTerminal(gnd, nets, netLevels) === Level.LOW;
}

/** The level on every pin of a placed chip. pins[n] is pin n; index 0 is unused. */
function readPins(p, nets, netLevels) {
  const pins = [Level.FLOAT];
  for (let pin = 1; pin <= p.chip.getPinCount(); pin++) {
    pins.push(levelOfTerminal(Terminals.terminalForChipPin(p.socket, pin), nets, netLevels));
  }
  return pins;
}

/** Adds one "short circuit" warning per net in CONFLICT, naming its drivers. */
function addConflictWarnings(nets, fixedDrivers, chipDrivers, netLevels, warnings) {
  // Group the drivers of every conflicted net, e.g. "IN1=HIGH", "S1.P3=LOW".
  const driversByNet = new Map();
  for (const drivers of [fixedDrivers, chipDrivers]) {
    for (const [terminal, level] of drivers) {
      const net = nets.find(terminal);
      if (netLevels.get(net) === Level.CONFLICT) {
        if (!driversByNet.has(net)) {
          driversByNet.set(net, []);
        }
        driversByNet.get(net).push(`${terminal}=${level}`);
      }
    }
  }
  for (const drivers of driversByNet.values()) {
    warnings.push(`Short circuit: ${drivers.join(', ')} are wired together but drive different levels`);
  }
}
