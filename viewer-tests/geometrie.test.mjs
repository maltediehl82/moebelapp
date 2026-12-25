import test from 'node:test';
import assert from 'node:assert/strict';
import * as g from '../app/src/main/assets/viewer/geometrie.js';

const L = [[0, 0], [6, 0], [6, 3], [3, 3], [3, 5], [0, 5]];

test('Fläche eines L-förmigen Raums', () => assert.equal(Math.abs(g.flaeche(L)), 24));

test('Möbel dürfen bündig an der Wand stehen, aber nicht hindurch', () => {
  assert.ok(g.imRaum(g.ecken(1, 0.5, 2, 1, 0), L));
  assert.ok(!g.imRaum(g.ecken(1, 0.45, 2, 1, 0), L));
});

test('Einspringende Ecke gilt als Wand', () => {
  assert.ok(!g.imRaum(g.ecken(3, 3, 1, 1, 0), L));
  assert.ok(!g.imRaum(g.ecken(2.9, 2.9, 3, 0.4, Math.PI / 4), L));
});

test('Drehrichtung entspricht rotation.y in three.js', () => {
  const [, , p] = g.ecken(0, 0, 2, 0, Math.PI / 2);
  assert.ok(Math.abs(p[0]) < 1e-9 && Math.abs(p[1] + 1) < 1e-9);
});

test('Gedrehte Rechtecke überlappen nur, wenn sie sich wirklich schneiden', () => {
  const a = g.ecken(0, 0, 1, 1, 0);
  assert.ok(!g.ueberlappt(a, g.ecken(1, 0, 1, 1, 0)));
  assert.ok(g.ueberlappt(a, g.ecken(0.9, 0, 1, 1, 0)));
  assert.ok(!g.ueberlappt(a, g.ecken(1.25, 1.25, 1, 1, Math.PI / 4)));
});

test('Gleiten endet am Hindernis und rutscht seitlich weiter', () => {
  const [x, z] = g.gleiten([1, 1], [5, 2], (px) => px <= 2);
  assert.ok(x <= 2 && x > 1.9 && Math.abs(z - 2) < 0.01);
});

test('Freier Platz wird gefunden oder ehrlich verneint', () => {
  const p = g.freierPlatz([0, 0], (x) => x > 0.45);
  assert.ok(p[0] > 0.45 && Math.hypot(...p) < 0.6);
  assert.equal(g.freierPlatz([0, 0], () => false, 1), null);
});

test('Wandnormalen zeigen nach innen, unabhängig vom Umlaufsinn', () => {
  for (const P of [L, [...L].reverse()]) for (const w of g.waende(P)) {
    const m = [(w.a[0] + w.b[0]) / 2 + w.n[0] * 0.05, (w.a[1] + w.b[1]) / 2 + w.n[1] * 0.05];
    assert.ok(g.punktInPolygon(m, L));
  }
});
