// Port step A: Level, UnionFind, Terminals.
// Run: node --test src/test/js/

import test from 'node:test';
import assert from 'node:assert/strict';

import { Level, levelOf, readsAsHighTtl } from '../../main/resources/static/engine/level.js';
import { UnionFind } from '../../main/resources/static/engine/union-find.js';
import * as Terminals from '../../main/resources/static/engine/terminals.js';
import { loadVectors } from './vectors.mjs';

test('Level: values are the same strings Java writes in JSON', () => {
  assert.deepEqual(Object.values(Level), ['LOW', 'HIGH', 'FLOAT', 'CONFLICT']);
  assert.ok(Object.isFrozen(Level));
});

test('Level: levelOf and the TTL rule (floating reads HIGH, conflict reads LOW)', () => {
  assert.equal(levelOf(true), Level.HIGH);
  assert.equal(levelOf(false), Level.LOW);
  assert.equal(readsAsHighTtl(Level.HIGH), true);
  assert.equal(readsAsHighTtl(Level.FLOAT), true);
  assert.equal(readsAsHighTtl(Level.LOW), false);
  assert.equal(readsAsHighTtl(Level.CONFLICT), false);
});

test('UnionFind: wires join terminals into nets', () => {
  const nets = new UnionFind(['A', 'B', 'C', 'D']);
  assert.ok(nets.contains('A'));
  assert.ok(!nets.contains('E'));
  assert.notEqual(nets.find('A'), nets.find('B'));

  nets.union('A', 'B');
  nets.union('C', 'D');
  assert.equal(nets.find('A'), nets.find('B'));
  assert.notEqual(nets.find('B'), nets.find('C'));

  nets.union('B', 'D'); // now all four are one net
  const root = nets.find('A');
  for (const x of ['B', 'C', 'D']) {
    assert.equal(nets.find(x), root);
  }
});

test('Terminals: same ids, in the same order, as Java (vectors/terminals.json)', () => {
  const expected = loadVectors('terminals.json');
  assert.deepEqual(Terminals.all(), expected.all);
  assert.deepEqual(Terminals.sockets(), expected.sockets);
  const s1Pins = [];
  for (let pin = 1; pin <= Terminals.TERMINALS_PER_SOCKET; pin++) {
    s1Pins.push(Terminals.terminalForChipPin('S1', pin));
  }
  assert.deepEqual(s1Pins, expected.s1ChipPins);
});
