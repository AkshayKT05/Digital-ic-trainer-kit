// =====================================================================
// wiring-check.js: port of WiringCheck.java
//
// Java → JavaScript:
//   A class with only one static method becomes a single exported function.
// =====================================================================

import { Level } from './level.js';
import * as Terminals from './terminals.js';

/**
 * A simple wiring check: looks at HOW the board is wired (not at the levels) and explains
 * common lab mistakes before they cause trouble:
 *   1. two drivers on one net (skipped if the net is already CONFLICT: the simulator has
 *      reported that short already),
 *   2. reversed power (a chip's Vcc pin on GND, or its GND pin on +5V),
 *   3. wired nets that nothing drives.
 *
 * @param {UnionFind} nets the nets, built from the wires
 * @param {Map<string, Chip>} chips socket → the chip placed in it
 * @param {Map<string, string>} netLevels net representative → final level
 * @returns {string[]} the warnings, in a stable order
 */
export function checkWiring(nets, chips, netLevels) {
  const warnings = [];

  // ---- Collect every "driver" terminal, with a readable name -----------------------------
  const drivers = new Map(); // terminal → name for messages
  drivers.set(Terminals.VCC, '+5V');
  drivers.set(Terminals.GND, 'GND');
  for (let i = 1; i <= Terminals.SWITCH_COUNT; i++) {
    drivers.set(Terminals.input(i), Terminals.input(i));
  }
  for (const clock of Terminals.clockSources()) {
    drivers.set(clock, `${clock} (${clockSourceName(clock)})`);
  }
  for (const [socket, chip] of chips) {
    for (const pin of sortedPins(chip.getOutputPins())) {
      const terminal = Terminals.terminalForChipPin(socket, pin);
      drivers.set(terminal, `${terminal} (${chip.getId()} output)`);
    }
  }

  // ---- Group the terminals by net -----------------------------------------------------------
  const members = new Map(); // net representative → its terminals, in Terminals.all() order
  for (const terminal of Terminals.all()) {
    const net = nets.find(terminal);
    if (!members.has(net)) {
      members.set(net, []);
    }
    members.get(net).push(terminal);
  }

  // ---- Check 1 and 3: count the drivers on every net --------------------------------------
  for (const [net, terminals] of members) {
    const netDrivers = terminals.filter((t) => drivers.has(t)).map((t) => drivers.get(t));

    if (netDrivers.length >= 2 && netLevels.get(net) !== Level.CONFLICT) {
      warnings.push(`Wiring: ${netDrivers.join(' and ')} are wired together. Only one output `
        + 'may drive a wire, or it is a short circuit as soon as they disagree.');
    }

    // A single terminal on its own is just "not wired", which is fine.
    if (netDrivers.length === 0 && terminals.length >= 2) {
      warnings.push(`Wiring: nothing drives the wire between ${terminals.join(', ')}. Connect it `
        + 'to a switch or a chip output (a floating TTL input reads as HIGH).');
    }
  }

  // ---- Check 2: reversed power ----------------------------------------------------------------
  const vccNet = nets.find(Terminals.VCC);
  const gndNet = nets.find(Terminals.GND);
  for (const [socket, chip] of chips) {
    const vccPin = Terminals.terminalForChipPin(socket, chip.getVccPin());
    const gndPin = Terminals.terminalForChipPin(socket, chip.getGndPin());
    if (nets.find(vccPin) === gndNet) {
      warnings.push(`Wiring: ${socket} (${chip.getId()}) pin ${chip.getVccPin()} is the +5V pin, `
        + 'but it is wired to GND.');
    }
    if (nets.find(gndPin) === vccNet) {
      warnings.push(`Wiring: ${socket} (${chip.getId()}) pin ${chip.getGndPin()} is the GND pin, `
        + 'but it is wired to +5V.');
    }
  }
  return warnings;
}

/** Which panel of the kit a clock source terminal belongs to, for the messages. */
function clockSourceName(clock) {
  if (clock === Terminals.CLOCK_GENERATOR) {
    return 'clock generator';
  }
  return clock.startsWith('MCLK') ? 'manual clock' : 'pulse generator';
}

/**
 * The pins of a Set in ascending order (Java: new TreeSet<>(pins)).
 * Note: a plain .sort() would sort numbers as text ("10" before "9"), so we pass a compare function.
 */
export function sortedPins(pins) {
  return [...pins].sort((a, b) => a - b);
}
