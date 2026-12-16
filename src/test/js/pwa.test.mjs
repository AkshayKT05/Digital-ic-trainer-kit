// PWA checks: the service worker must cache every file of the app (otherwise that file is
// missing when offline), and the manifest must point at icons that exist.
// Run: node --test src/test/js/

import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const STATIC_DIR = fileURLToPath(new URL('../../main/resources/static/', import.meta.url));

/** Every file under static/, as "./path/with/slashes". */
function allStaticFiles(dir = STATIC_DIR) {
  const files = [];
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) {
      files.push(...allStaticFiles(path));
    } else {
      files.push(`./${relative(STATIC_DIR, path).split(sep).join('/')}`);
    }
  }
  return files;
}

/** The PRECACHE list from service-worker.js (read as text: it is not a module). */
function precacheList() {
  const source = readFileSync(join(STATIC_DIR, 'service-worker.js'), 'utf8');
  const block = source.match(/const PRECACHE = \[([\s\S]*?)\];/);
  assert.ok(block, 'service-worker.js has no PRECACHE list');
  return [...block[1].matchAll(/'([^']+)'/g)].map((m) => m[1]);
}

test('service worker caches every app file, and only files that exist', () => {
  const expected = allStaticFiles()
    .filter((f) => f !== './service-worker.js') // the browser keeps the worker itself
    .sort();
  const listed = precacheList().filter((f) => f !== './').sort(); // './' is index.html
  assert.deepEqual(listed, expected,
    'Update PRECACHE in service-worker.js (and bump CACHE_NAME) when you add or remove a file');
});

test('manifest: names, standalone display, relative paths, icons that exist', () => {
  const manifest = JSON.parse(readFileSync(join(STATIC_DIR, 'manifest.webmanifest'), 'utf8'));
  assert.ok(manifest.name && manifest.short_name);
  assert.ok(manifest.short_name.length <= 12, 'short_name is cut off under the icon if longer');
  assert.equal(manifest.display, 'standalone');
  assert.equal(manifest.start_url, './');
  assert.equal(manifest.scope, './');
  const sizes = manifest.icons.map((icon) => icon.sizes);
  assert.ok(sizes.includes('192x192') && sizes.includes('512x512'), 'installing needs 192 and 512 px icons');
  for (const icon of manifest.icons) {
    assert.ok(!icon.src.startsWith('/'), `${icon.src}: use a relative path (GitHub Pages)`);
    assert.ok(existsSync(join(STATIC_DIR, icon.src)), `${icon.src} does not exist`);
  }
});
