// =====================================================================
// chip.js: port of Chip.java
//
// Java → JavaScript:
//   - Java's `abstract class` with `abstract` methods: JavaScript has classes but no
//     `abstract`. So the "abstract" methods here throw an error, which tells you at once
//     if a chip forgot to implement one.
//   - `private final` fields: we use normal properties (id, name, ...) and keep the Java
//     getters (getId(), getName(), ...) so the ported simulator reads like the Java one.
//   - Set<Integer> → Set of numbers, Map<Integer, Level> → Map with number keys.
//     (In a plain object the keys would become strings; a Map keeps them as numbers.)
// =====================================================================

/**
 * Base class for every IC that can sit in a socket. A chip knows its pinout and how to
 * compute its outputs from its inputs. It does NOT know about sockets, wires or nets;
 * that is the simulator's job. The simulator creates a fresh chip object per socket.
 */
export class Chip {
  constructor(id, name, pinCount, vccPin, gndPin) {
    this.id = id;
    this.name = name;
    this.pinCount = pinCount;
    this.vccPin = vccPin;
    this.gndPin = gndPin;
  }

  /** Part number, e.g. "7408". */
  getId() {
    return this.id;
  }

  /** Human readable name, e.g. "Quad 2-input AND". */
  getName() {
    return this.name;
  }

  getPinCount() {
    return this.pinCount;
  }

  getVccPin() {
    return this.vccPin;
  }

  getGndPin() {
    return this.gndPin;
  }

  /** "Abstract": the pin numbers this chip drives, as a Set of numbers. */
  getOutputPins() {
    throw new Error(`${this.id}: getOutputPins() is not implemented`);
  }

  /**
   * "Abstract": computes the outputs. Only called when the chip is powered.
   * @param {string[]} pins the level on every pin; pins[n] is pin n (index 0 unused)
   * @returns {Map<number, string>} the level each output pin drives
   */
  evaluate(pins) {
    throw new Error(`${this.id}: evaluate() is not implemented`);
  }

  /** "Abstract": the datasheet name of every pin, pin 1 first ("/" = active LOW). */
  getPinLabels() {
    throw new Error(`${this.id}: getPinLabels() is not implemented`);
  }
}
