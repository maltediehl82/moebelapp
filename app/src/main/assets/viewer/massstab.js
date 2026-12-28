// Maßstab: Eine Umwandlung aus Bildern kennt nur Verhältnisse, keine Meter.
// Hier wird die Größe anhand üblicher Maße geschätzt und auf den ganzen Raum übertragen.
import { waende } from './geometrie.js';

/** Übliche Durchgangsbreite einer Zimmertür in Deutschland. */
const TUER = 0.8;
const UEBLICH = [
  [/esstisch|schreibtisch/i, 0.75, 3, 'Tischhöhe'],
  [/stuhl/i, 0.86, 1.5, 'Stuhlhöhe'],
  [/arbeitsplatte|küchenzeile|unterschrank/i, 0.91, 3, 'Höhe der Arbeitsplatte'],
];

/** Geschätzter Faktor von den Einheiten der Szene auf Meter, dazu die benutzten Anhaltspunkte. */
export function schaetzen(def) {
  const H = [];
  for (const o of def.raum.oeffnungen || []) if (o.art === 'tuer') H.push([TUER / o.breite, 4, 'Türbreite'], [2.0 / o.hoehe, 4, 'Türhöhe']);
  for (const d of def.gegenstaende) for (const [m, soll, gewicht, grund] of UEBLICH) if (m.test(d.name) && !/hocker/i.test(d.name)) H.push([soll / d.masse[1], gewicht, grund]);
  H.push([2.5 / def.raum.hoehe, 1.5, 'Raumhöhe']);
  // Gewichteter Median: Ein einzelner Ausreißer (Barhocker, Altbaudecke) verdirbt die Schätzung nicht.
  H.sort((a, b) => a[0] - b[0]); const halb = H.reduce((s, h) => s + h[1], 0) / 2; let s = 0, faktor = 1;
  for (const h of H) { s += h[1]; if (s >= halb) { faktor = h[0]; break; } }
  const grund = [...new Set(H.filter((h) => Math.abs(h[0] / faktor - 1) < 0.08).sort((a, b) => b[1] - a[1]).map((h) => h[2]))].slice(0, 2);
  return { faktor, grund };
}

/** Vergrößert oder verkleinert die ganze Szene gleichmäßig. */
export function skaliere(def, f) {
  if (f === 1) return def;
  const n = structuredClone(def), m = (a) => a.map((v) => v * f);
  n.raum.umriss = n.raum.umriss.map(m); n.raum.hoehe *= f;
  for (const o of n.raum.oeffnungen || []) for (const k of ['von', 'breite', 'unten', 'hoehe']) o[k] *= f;
  for (const d of n.gegenstaende) { d.position = m(d.position); d.masse = m(d.masse); }
  raumMit(n.raum, f); n.start.x *= f; n.start.z *= f; if (n.start.blick) n.start.blick = m(n.start.blick);
  return n;
}

/** Fotos auf Wänden und Boden sowie gemeldete Lücken wachsen mit. */
function raumMit(r, f) {
  for (const b of r.wandbilder || []) if (b.anker) { b.anker.p = b.anker.p.map((v) => v * f); b.anker.laenge *= f; b.anker.hoehe *= f; }
  if (r.bodenbild) for (const k of ['breite', 'tiefe', 'x', 'z']) if (k in r.bodenbild) r.bodenbild[k] *= f;
  for (const l of r.luecken || []) { l.von *= f; l.bis *= f; }
}

/** Zieht eine gesicherte Anordnung mit. Eigene Möbel behalten ihre echten Maße, nur ihr Platz wandert. */
export function skaliereAnordnung(a, f) {
  const n = structuredClone(a); for (const t of Object.values(n.teile)) { t.x *= f; t.y *= f; t.z *= f; }
  if (n.raum) { const r = n.raum; r.umriss = r.umriss.map((p) => p.map((v) => v * f)); r.hoehe *= f; for (const o of r.oeffnungen || []) for (const k of ['von', 'breite', 'unten', 'hoehe']) o[k] *= f; raumMit(r, f); }
  return n;
}

export const strecke = (a, b) => Math.hypot(a[0] - b[0], a[1] - b[1], a[2] - b[2]);

/** Stellen, an denen sich eine Länge gut vergleichen lässt: Türkante, Türbreite, freie Wand. */
export function vorschlaege(def, belegt = () => false) {
  const W = waende(def.raum.umriss), L = [], O = def.raum.oeffnungen || [];
  const senkrecht = (i, s, ort, zu = 0) => { const w = W[i], x = w.a[0] + w.u[0] * s + w.n[0] * 0.01, z = w.a[1] + w.u[1] * s + w.n[1] * 0.01; if (!belegt(x + w.n[0] * 0.2, z + w.n[1] * 0.2)) L.push({ ort, laenge: 1, a: [x, 0, z], b: [x, 1, z], normale: w.n, blick: [x + w.u[0] * zu, z + w.u[1] * zu] }); };
  for (const o of O) if (o.art === 'tuer') {
    const s = [o.von - 0.16, o.von + o.breite + 0.16].find((v) => v > 0.05 && v < W[o.wand].laenge - 0.05);
    const m = o.von + o.breite / 2; senkrecht(o.wand, s ?? m, 'neben der Tür', s === undefined ? 0 : Math.sign(m - s) * 0.4); // Tür als Vergleich mit ins Bild
  }
  for (const o of O) if (o.art === 'tuer') {
    const w = W[o.wand], q = (s) => [w.a[0] + w.u[0] * s + w.n[0] * 0.02, Math.min(1.2, o.unten + o.hoehe * 0.6), w.a[1] + w.u[1] * s + w.n[1] * 0.02], m = q(o.von + o.breite / 2);
    L.push({ ort: 'über die Türbreite, meist 80 cm', laenge: TUER, a: q(o.von), b: q(o.von + o.breite), normale: w.n, blick: [m[0], m[2]] });
  }
  const frei = W.map((w, i) => [w.laenge, i]).sort((a, b) => b[0] - a[0]);
  for (const [l, i] of frei) {
    const vorher = L.length;
    for (const q of [0.5, 0.35, 0.65, 0.2, 0.8]) { if (!O.some((o) => o.wand === i && l * q > o.von - 0.1 && l * q < o.von + o.breite + 0.1)) senkrecht(i, l * q, 'an der Wand'); if (L.length > vorher) break; }
    if (L.length > vorher) break;
  }
  return L;
}

/** „2,01“ oder „2.01“ in Meter, sonst null. */
export function meter(text) { const v = Number(String(text).trim().replace(',', '.')); return v >= 0.05 && v <= 30 ? v : null; }
