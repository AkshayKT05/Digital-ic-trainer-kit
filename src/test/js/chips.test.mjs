// Port steps B-D: the chips. Every truth-table row from Java must give the same outputs.
// Run: node --test src/test/js/

import test from 'node:test';
import assert from 'node:assert/strict';

import { ChipLibrary } from '../../main/resources/static/engine/chip-library.js';
import { loadVectors, LETTER_TO_LEVEL } from './vectors.mjs';

const library = ChipLibrary.standard();
const LEVEL_TO_LETTER = Object.fromEntries(
  Object.entries(LETTER_TO_LEVEL).map(([letter, level]) => [level, letter]));

for (const table of loadVectors('truth-tables.json')) {
  test(`${table.chipId}: truth table matches Java (${table.rows.length} rows)`, () => {
    assert.ok(library.contains(table.chipId), `chip ${table.chipId} is not ported yet`);
    const chip = library.create(table.chipId);
    assert.deepEqual([...chip.getOutputPins()].sort((a, b) => a - b), table.outputPins);

    for (const [pinLetters, expectedOutputs] of table.rows) {
      // pins[0] is unused, so pin numbers match the datasheet (like Java).
      const pins = ['FLOAT', ...[...pinLetters].map((letter) => LETTER_TO_LEVEL[letter])];
      const result = chip.evaluate(pins);
      const actualOutputs = table.outputPins.map((pin) => LEVEL_TO_LETTER[result.get(pin)]).join('');
      assert.equal(actualOutputs, expectedOutputs, `${table.chipId} with pins ${pinLetters}`);
    }
  });
}
