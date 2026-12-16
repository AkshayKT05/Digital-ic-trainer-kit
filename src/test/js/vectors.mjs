// Loads the shared test vectors written by ExportVectorsTest.java (see vectors/README.md).
// Run `mvnw.cmd test` first if the files are missing or out of date.

import { readFileSync } from 'node:fs';

const VECTOR_DIR = new URL('../resources/vectors/', import.meta.url);

/** Reads one vector file, e.g. loadVectors('chips.json'). */
export function loadVectors(fileName) {
  return JSON.parse(readFileSync(new URL(fileName, VECTOR_DIR), 'utf8'));
}

/** The letters used in truth-tables.json, and the level each one stands for. */
export const LETTER_TO_LEVEL = Object.freeze({ H: 'HIGH', L: 'LOW', F: 'FLOAT', C: 'CONFLICT' });
