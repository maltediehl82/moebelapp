import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import * as m from '../app/src/main/assets/viewer/massstab.js';

const demo = JSON.parse(readFileSync(new URL('../app/src/main/assets/viewer/demo/szene.json', import.meta.url)));

test('Schätzung findet den Maßstab einer beliebig vergrößerten Szene', () => {
  for (const f of [0.31, 1, 4.2]) {
    const s = m.schaetzen(m.skaliere(demo, f));
    assert.ok(Math.abs(s.faktor * f - 1) < 0.05, `${s.faktor * f}`);
    assert.ok(s.grund.length > 0);
  }
});

test('Ein Ausreißer verdirbt die Schätzung nicht', () => {
  const d = structuredClone(demo); d.gegenstaende.push({ id: 'x', name: 'Stuhl', masse: [1, 0.2, 1], position: [0, 0, 0] });
  assert.ok(Math.abs(m.schaetzen(d).faktor - 1) < 0.05);
});

test('Skalieren erhält Verhältnisse und lässt das Original unberührt', () => {
  const d = m.skaliere(demo, 2);
  assert.equal(d.raum.hoehe, demo.raum.hoehe * 2);
  assert.deepEqual(d.gegenstaende[2].masse, demo.gegenstaende[2].masse.map((v) => v * 2));
  assert.equal(demo.raum.hoehe, 2.6);
});

test('Eigene Möbel wandern mit, behalten aber ihre Maße', () => {
  const a = m.skaliereAnordnung({ teile: { n: { x: 1, y: 0, z: 2, d: { masse: [0.8, 2, 0.4] } } } }, 1.5);
  assert.equal(a.teile.n.z, 3); assert.deepEqual(a.teile.n.d.masse, [0.8, 2, 0.4]);
});

test('Vorschläge sind genau einen Meter lang, auch ohne Tür', () => {
  const ohne = structuredClone(demo); ohne.raum.oeffnungen = [];
  for (const d of [demo, ohne]) { const v = m.vorschlaege(d); assert.ok(v.length); for (const s of v) if (s.laenge === 1) assert.ok(Math.abs(m.strecke(s.a, s.b) - 1) < 1e-9); }
  assert.equal(m.vorschlaege(demo)[0].ort, 'neben der Tür');
  const t = m.vorschlaege(demo)[1]; assert.equal(t.laenge, 0.8); assert.ok(Math.abs(m.strecke(t.a, t.b) - 0.95) < 1e-9);
});

test('Längen mit Komma und Punkt', () => { assert.equal(m.meter('2,01'), 2.01); assert.equal(m.meter(' 1 '), 1); assert.equal(m.meter('0'), null); assert.equal(m.meter('zwei'), null); });
