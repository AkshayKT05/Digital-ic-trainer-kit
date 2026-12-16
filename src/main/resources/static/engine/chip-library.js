// =====================================================================
// chip-library.js: port of ChipLibrary.java
//
// Java → JavaScript:
//   Java stores a Supplier<Chip> per id, written as a method reference: IC7408::new.
//   JavaScript has no method references, but functions are values, so a "supplier"
//   is simply a small function that makes a new chip: () => new IC7408().
//   LinkedHashMap → Map (a JavaScript Map also remembers insertion order).
// =====================================================================

import { IC7400 } from './chips/ic7400.js';
import { IC7402 } from './chips/ic7402.js';
import { IC7404 } from './chips/ic7404.js';
import { IC7408 } from './chips/ic7408.js';
import { IC7432 } from './chips/ic7432.js';
import { IC7486 } from './chips/ic7486.js';
import { IC7483 } from './chips/ic7483.js';
import { IC74151 } from './chips/ic74151.js';
import { IC74153 } from './chips/ic74153.js';
import { IC74138 } from './chips/ic74138.js';
import { IC74139 } from './chips/ic74139.js';
import { IC7474 } from './chips/ic7474.js';
import { IC7476 } from './chips/ic7476.js';
import { IC7495 } from './chips/ic7495.js';
import { IC74194 } from './chips/ic74194.js';
import { IC7490 } from './chips/ic7490.js';
import { IC7493 } from './chips/ic7493.js';

/**
 * Registry of every IC the simulator knows, keyed by part number ("7408").
 * We store a factory per chip, not one shared chip object, so each socket gets its own
 * instance (flip-flops keep their memory in it).
 *
 * To add a new IC: write it in engine/chips/ (in Java AND here), register it in
 * standard() in the same order as Java, and re-run the vectors.
 */
export class ChipLibrary {
  constructor() {
    this.factories = new Map(); // id → function that makes a new chip
  }

  /** Creates the library with all the ICs that are implemented so far (same order as Java). */
  static standard() {
    const library = new ChipLibrary();
    library.register(() => new IC7400());
    library.register(() => new IC7402());
    library.register(() => new IC7404());
    library.register(() => new IC7408());
    library.register(() => new IC7432());
    library.register(() => new IC7486());
    // Arithmetic
    library.register(() => new IC7483());
    // Multiplexers and decoders
    library.register(() => new IC74151());
    library.register(() => new IC74153());
    library.register(() => new IC74138());
    library.register(() => new IC74139());
    // Flip-flops (sequential: they remember, see SequentialChip)
    library.register(() => new IC7474());
    library.register(() => new IC7476());
    // Shift registers
    library.register(() => new IC7495());
    library.register(() => new IC74194());
    // Counters
    library.register(() => new IC7490());
    library.register(() => new IC7493());
    return library;
  }

  /** Adds a chip type. Its id is read from a sample instance. */
  register(factory) {
    this.factories.set(factory().getId(), factory);
  }

  /** Returns true if a chip with this id exists. */
  contains(id) {
    return this.factories.has(id);
  }

  /** Creates a new chip instance. Throws if the id is unknown. */
  create(id) {
    const factory = this.factories.get(id);
    if (factory === undefined) {
      throw new Error(`Unknown chip: ${id}`);
    }
    return factory();
  }

  /** One sample instance of every chip, for listing in the UI. */
  listAll() {
    return [...this.factories.values()].map((factory) => factory());
  }
}
