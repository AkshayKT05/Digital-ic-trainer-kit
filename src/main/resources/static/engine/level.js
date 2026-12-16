// =====================================================================
// level.js: port of Level.java
//
// Java → JavaScript:
//   Java has enums: `enum Level { LOW, HIGH, FLOAT, CONFLICT }`. JavaScript has none, so
//   we use a frozen object whose values are plain strings. Object.freeze() makes it
//   read-only, so `Level.HIGH = 'x'` cannot happen by accident.
//   Strings are handy here: Jackson writes the Java enum as "HIGH" in JSON, so our
//   levels look exactly like the server's and can be compared with ===.
//
//   An enum's methods (Level.of(), level.readsAsHighTtl()) become plain functions,
//   because a string cannot carry methods.
// =====================================================================

/**
 * The logic level on a terminal or net.
 *   LOW / HIGH: a normal 0 / 1.
 *   FLOAT:      nothing drives the net.
 *   CONFLICT:   two drivers disagree (a short circuit on real hardware).
 */
export const Level = Object.freeze({
  LOW: 'LOW',
  HIGH: 'HIGH',
  FLOAT: 'FLOAT',
  CONFLICT: 'CONFLICT',
});

/** Converts a boolean into Level.HIGH or Level.LOW (Java: Level.of(boolean)). */
export function levelOf(value) {
  return value ? Level.HIGH : Level.LOW;
}

/**
 * How a TTL (74xx) input reads a level (Java: level.readsAsHighTtl()).
 * A floating TTL input behaves like HIGH. A CONFLICT reads as LOW (the simulator
 * already warns about the short).
 */
export function readsAsHighTtl(level) {
  return level === Level.HIGH || level === Level.FLOAT;
}
