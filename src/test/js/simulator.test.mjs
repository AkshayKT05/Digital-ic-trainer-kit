// The whole JS engine against the Java engine: the chip list (GET /api/chips) and every
// step of every scenario in simulator.json (POST /api/simulate).
// Run: node --test src/test/js/

import test from 'node:test';
import assert from 'node:assert/strict';

import { listChips, simulate } from '../../main/resources/static/engine/local-engine.js';
import { loadVectors } from './vectors.mjs';

test('chip list matches GET /api/chips (same chips, order, pins and labels)', () => {
  assert.deepEqual(listChips(), loadVectors('chips.json'));
});

for (const scenario of loadVectors('simulator.json')) {
  test(`simulator: ${scenario.name} (${scenario.steps.length} steps)`, () => {
    scenario.steps.forEach(({ request, response }, index) => {
      // structuredClone: the engine gets its own copy, so it cannot change the vectors.
      const actual = simulate(structuredClone(request));
      const where = `${scenario.name}, step ${index + 1}`;
      // Warnings must match exactly, including their order.
      assert.deepEqual(actual.warnings, response.warnings, `${where}: warnings`);
      // deepEqual ignores the order of object keys, which is what we want here.
      assert.deepEqual(actual.levels, response.levels, `${where}: levels`);
      assert.deepEqual(actual.chipState, response.chipState, `${where}: chipState`);
      assert.deepEqual(actual.chipOutputs, response.chipOutputs, `${where}: chipOutputs`);
    });
  });
}
