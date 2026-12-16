// =====================================================================
// terminals.js: port of Terminals.java
//
// Java → JavaScript:
//   Terminals.java is a class with only static methods and a private constructor (so
//   nobody makes a Terminals object). In JavaScript a module already is such a
//   "namespace", so we simply export constants and functions:
//     import * as Terminals from './terminals.js';
//     Terminals.input(3)  // "IN3", just like the Java call
// =====================================================================

export const SWITCH_COUNT = 16;
export const OUTPUT_COUNT = 16;
export const SOCKET_COUNT = 4;
export const TERMINALS_PER_SOCKET = 16;

export const VCC = 'VCC';
export const GND = 'GND';

// Clock sources. They drive their net like an input switch; the browser decides their
// level over time and sends it with every request (the "clocks" field).
/** Clock generator output (adjustable frequency). */
export const CLOCK_GENERATOR = 'CLK';
/** Manual clock, HIGH terminal: normally LOW, gives a HIGH pulse when its button is pressed. */
export const MANUAL_CLOCK_HIGH = 'MCLK.H';
/** Manual clock, LOW terminal: normally HIGH, gives a LOW pulse when its button is pressed. */
export const MANUAL_CLOCK_LOW = 'MCLK.L';
/** Pulse generator, HIGH output (Q). */
export const PULSE_HIGH = 'PULSE.H';
/** Pulse generator, LOW output (the inverse of PULSE.H). */
export const PULSE_LOW = 'PULSE.L';

export function input(n) {
  return `IN${n}`;
}

export function output(n) {
  return `OUT${n}`;
}

/** "S1".."S4". */
export function socket(n) {
  return `S${n}`;
}

/** Socket terminal number n (1..16), e.g. "S2.P5". */
export function socketPin(socketName, n) {
  return `${socketName}.P${n}`;
}

export function socketVcc(socketName) {
  return `${socketName}.VCC`;
}

export function socketGnd(socketName) {
  return `${socketName}.GND`;
}

/**
 * Which socket terminal a chip pin sits on. This is the ONLY place that decides it
 * (the same rule as Terminals.terminalForChipPin in Java): chip pin n sits on terminal n.
 * If the real kit turns out to differ, change it here AND in Java.
 */
export function terminalForChipPin(socketName, chipPin) {
  return socketPin(socketName, chipPin);
}

/** All socket names, "S1".."S4". */
export function sockets() {
  const list = [];
  for (let s = 1; s <= SOCKET_COUNT; s++) {
    list.push(socket(s));
  }
  return list;
}

/** The five clock source terminals, in a fixed order. */
export function clockSources() {
  return [CLOCK_GENERATOR, MANUAL_CLOCK_HIGH, MANUAL_CLOCK_LOW, PULSE_HIGH, PULSE_LOW];
}

/** Every terminal on the board, in the same order as Terminals.all() in Java. */
export function all() {
  const list = [];
  for (let i = 1; i <= SWITCH_COUNT; i++) {
    list.push(input(i));
  }
  for (let i = 1; i <= OUTPUT_COUNT; i++) {
    list.push(output(i));
  }
  for (const s of sockets()) {
    for (let p = 1; p <= TERMINALS_PER_SOCKET; p++) {
      list.push(socketPin(s, p));
    }
    list.push(socketVcc(s));
    list.push(socketGnd(s));
  }
  list.push(VCC);
  list.push(GND);
  list.push(...clockSources()); // added last, so the order of the others stays the same
  return list;
}
