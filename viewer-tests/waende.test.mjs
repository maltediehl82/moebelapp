import test from 'node:test';
import assert from 'node:assert/strict';
import * as G from '../app/src/main/assets/viewer/geometrie.js';
import { skaliereAnordnung } from '../app/src/main/assets/viewer/massstab.js';

const Q = [[0, 0], [4, 0], [4, 3], [0, 3]], nah = (a, b) => assert.ok(a.flat().every((v, i) => Math.abs(v - b.flat()[i]) < 1e-9), JSON.stringify(a));

test('Wand nach außen und innen schieben, Nachbarn wachsen mit', () => {
  nah(G.wandVersetzen(Q, 1, -1).umriss, [[0, 0], [5, 0], [5, 3], [0, 3]]);
  nah(G.wandVersetzen(Q, 3, 0.5).umriss, [[0.5, 0], [4, 0], [4, 3], [0.5, 3]]);
  const S = [[0, 0], [4, 0], [5, 3], [0, 3]], v = G.wandVersetzen(S, 0, -1).umriss; // schiefe Nachbarwand wird verlängert
  nah(v, [[0, -1], [4 - 1 / 3, -1], [5, 3], [0, 3]]);
});

test('Geteilte Wand bildet einen Absatz, der sich wieder schließen lässt', () => {
  const t = G.wandTeilen(Q, 0, 1.5); assert.deepEqual(t.herkunft, [0, 0, 1, 2, 3]);
  const n = G.wandVersetzen(t.umriss, 1, -1); nah(n.umriss, [[0, 0], [1.5, 0], [1.5, -1], [4, -1], [4, 3], [0, 3]]); assert.deepEqual(n.herkunft, [0, -1, 1, 2, 3, 4]);
  assert.ok(G.gueltig(n.umriss, t.umriss)); assert.equal(G.wandVersetzen(n.umriss, 2, 1).umriss.length, 5);
});

test('Unmögliche Umrisse werden erkannt', () => {
  assert.ok(!G.gueltig(G.wandVersetzen(Q, 1, 4.5).umriss, Q)); assert.ok(!G.gueltig(G.wandVersetzen(Q, 1, 4).umriss, Q)); assert.ok(G.gueltig(Q, Q));
  const L = [[0, 0], [4, 0], [4, 1], [2, 1], [2, 3], [0, 3]]; assert.ok(!G.gueltig(G.wandVersetzen(L, 0, 1.5).umriss, L)); assert.ok(!G.gueltig(G.wandVersetzen(L, 5, 2.4).umriss, L));
});

test('Türen und Lücken bleiben an ihrer Stelle im Raum', () => {
  const neu = G.wandVersetzen(Q, 3, -1), o = G.mitnehmen([{ wand: 0, von: 1, breite: 0.8, art: 'tuer' }], Q, neu)[0]; assert.equal(o.von, 2);
  const t = G.wandTeilen(Q, 0, 1.5); assert.deepEqual(G.mitnehmen([{ wand: 0, von: 2, breite: 1 }, { wand: 1, von: 0, breite: 1 }], Q, t).map((x) => [x.wand, x.von]), [[1, 0.5], [2, 0]]);
  assert.equal(G.mitnehmen([{ wand: 0, von: 1, breite: 1 }], Q, t).length, 0);
});

test('Nächste Wand und Aufmaß mit berichtigtem Raum', () => {
  assert.equal(G.naechsteWand(Q, [3.8, 1.5]).wand, 1);
  const a = skaliereAnordnung({ teile: {}, raum: { umriss: Q, hoehe: 2, oeffnungen: [], wandbilder: [{ wand: 0, anker: { p: [0, 0], laenge: 4, hoehe: 2 } }], luecken: [{ wand: 0, von: 1, bis: 2 }] } }, 2);
  assert.deepEqual([a.raum.umriss[2], a.raum.hoehe, a.raum.wandbilder[0].anker.laenge, a.raum.luecken[0].bis], [[8, 6], 4, 8, 4]);
});
