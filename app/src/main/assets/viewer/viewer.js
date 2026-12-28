import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { BAUARTEN } from './bauarten.js';
import { ankern, baueRaum, baueHimmel } from './raum.js';
import * as G from './geometrie.js';
import * as S from './massstab.js';

const $ = (id) => document.getElementById(id), GRAD = Math.PI / 180, AUGE = 1.6;

// ---------- Verbindung zur App (im Browser: Ersatz mit localStorage) ----------
const app = window.MoebelApp, param = new URLSearchParams(location.search);
const auftrag = app ? JSON.parse(app.start()) : (() => {
  let anordnung = null; try { anordnung = JSON.parse(localStorage.getItem('anordnung')); } catch { /* leer */ }
  return { szene: param.get('szene') || 'demo/szene.json', anordnung, moebel: [] };
})();
function speichern(json) { if (app) app.speichern(json); else try { localStorage.setItem('anordnung', json); } catch { /* egal */ } }

// ---------- Grundgerüst ----------
const renderer = new THREE.WebGLRenderer({ canvas: $('bild'), antialias: true, powerPreference: 'high-performance' });
renderer.setPixelRatio(Math.min(devicePixelRatio, 2)); renderer.shadowMap.enabled = true; renderer.shadowMap.type = THREE.PCFSoftShadowMap; renderer.shadowMap.autoUpdate = false;
renderer.toneMapping = THREE.AgXToneMapping; renderer.toneMappingExposure = 1.75;
const szene = new THREE.Scene(), kamera = new THREE.PerspectiveCamera(65, 1, 0.05, 150);
const pmrem = new THREE.PMREMGenerator(renderer); szene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
szene.background = new THREE.Color('#2a3645'); const himmel = baueHimmel(); szene.add(himmel);
const sonne = new THREE.DirectionalLight('#fff0d8', 4.2); sonne.castShadow = true; sonne.shadow.mapSize.set(2048, 2048); sonne.shadow.bias = -0.0004; sonne.shadow.normalBias = 0.02; sonne.shadow.radius = 4; szene.add(sonne, sonne.target);
const streulicht = new THREE.HemisphereLight('#e8f0f8', '#b89a78', 0.7); szene.add(streulicht);

let schmutzig = true, abend = false, vonOben = false, raum, def, gewaehlt = null;
let raumEigen = false, raumUrsprung = null; // berichtigte Wände, Stand vor jeder Berichtigung
let massstab = { faktor: 1, bestaetigt: true, grund: [] };
const teile = new Map(), verlauf = [], blick = { w: 0, n: -0.08 }, ort = { x: 0, z: 0 }, karte = { x: 0, z: 0, h: 9, quer: false };
const neuZeichnen = (schatten = false) => { schmutzig = true; if (schatten) renderer.shadowMap.needsUpdate = true; };

let hinweisUhr;
function hinweis(t) { $('hinweis').textContent = t; $('hinweis').classList.add('an'); clearTimeout(hinweisUhr); hinweisUhr = setTimeout(() => $('hinweis').classList.remove('an'), 2600); }

// ---------- Gegenstände ----------
const gltf = new GLTFLoader();
let wurzel = '';
async function ladeModell(d) {
  const m = (await gltf.loadAsync(new URL(d.modell, wurzel).href)).scene, k = new THREE.Box3().setFromObject(m), s = k.getSize(new THREE.Vector3()), c = k.getCenter(new THREE.Vector3());
  // Modell auf die gemessenen Maße bringen und Ursprung in die Bodenmitte legen.
  const f = d.masse.map((v, i) => v / (s.getComponent(i) || 1)), g = new THREE.Group(); m.position.sub(new THREE.Vector3(c.x, k.min.y, c.z)); g.add(m); g.scale.set(...f);
  const huelle = new THREE.Group(); huelle.add(g); huelle.traverse((o) => { if (o.isMesh) o.castShadow = o.receiveShadow = true; });
  if (d.funktion === 'licht') { const l = new THREE.PointLight('#ffcf9a', 0, 8, 1.8); l.position.y = d.masse[1] * (d.halt === 'decke' ? 0.4 : 0.85); huelle.add(l);
    // Materialien namens „leuchtet“ gehören zum Schirm oder zur Birne.
    const schirme = new Set(); huelle.traverse((o) => { if (o.isMesh && o.material.name.startsWith('leuchtet')) { o.castShadow = false; o.material.emissive.set('#ffd9ab'); if (o.material.map) o.material.emissiveMap = o.material.map; schirme.add(o.material); } });
    const staerke = d.halt === 'decke' ? 9 : Math.min(7, 1.5 + d.masse[1] * 4), schalten = (an) => { l.intensity = an ? staerke : 0; for (const m of schirme) m.emissiveIntensity = an ? 1.1 : 0; }; schalten(false); huelle.userData.schalten = schalten; }
  return huelle;
}
const kontakt = (() => { const c = document.createElement('canvas'); c.width = c.height = 128; const x = c.getContext('2d'); x.filter = 'blur(10px)'; x.fillStyle = '#000'; x.fillRect(24, 24, 80, 80); return new THREE.CanvasTexture(c); })();

/** Bilddateien in `optionen` liegen neben der Szene; vollständige Adressen (eigene Möbel) bleiben. */
const bilderAufloesen = (o) => { const n = { ...o }; for (const k of ['bild', 'vorn', 'oben']) if (n[k]) n[k] = new URL(n[k], wurzel).href; return n; };
async function anlegen(d, extra = false) {
  const g = d.modell ? await ladeModell(d) : (BAUARTEN[d.bauart] || BAUARTEN.foto)(d.masse, bilderAufloesen(d.optionen || (d.farbe ? { farbe: d.farbe } : {})));
  const t = { id: d.id, d, g, extra, b: d.masse[0], h: d.masse[1], t: d.masse[2], eigen: null, x: d.position[0], y: d.position[1], z: d.position[2], w: (d.drehung || 0) * GRAD, halt: d.halt || 'boden', klein: !!d.klein, ablage: !!d.ablage, flach: d.masse[1] < 0.05, an: false, weg: false, auf: null };
  g.traverse((o) => { if (o.isMesh) o.userData.teil = t.id; });
  if (t.halt === 'boden' && !t.flach) {
    // Weicher Kontaktschatten, damit Möbel auch ohne Sonne satt auf dem Boden stehen.
    const s = new THREE.Mesh(new THREE.PlaneGeometry(t.b * 1.6, t.t * 1.6).rotateX(-Math.PI / 2), new THREE.MeshBasicMaterial({ map: kontakt, transparent: true, opacity: 0.42, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -2 })); s.position.y = 0.014; s.renderOrder = 1; s.raycast = () => {}; g.add(s);
  }
  teile.set(t.id, t); szene.add(g); setzen(t); g.userData.laden?.then(() => neuZeichnen()).catch(() => hinweis('Das Foto konnte nicht geladen werden.')); return t;
}
/** Setzt eigene Maße [Breite, Höhe, Tiefe]. `null` stellt die ursprünglichen wieder her. */
function massSetzen(t, m) {
  const [b, h, d] = m || t.d.masse, dh = h - t.h; t.eigen = m || null; t.b = b; t.h = h; t.t = d; t.flach = h < 0.05;
  t.g.scale.set(b / t.d.masse[0], h / t.d.masse[1], d / t.d.masse[2]); return dh;
}
function setzen(t) { t.g.position.set(t.x, t.y, t.z); t.g.rotation.y = t.w; t.g.visible = !t.weg; neuZeichnen(true); }
const kinder = (t) => [...teile.values()].filter((k) => k.auf === t.id && !k.weg);
const fuss = (t, x = t.x, z = t.z, w = t.w) => G.ecken(x, z, t.b, t.t, w);

function frei(t, x, z, w = t.w, y = t.y) {
  const E = fuss(t, x, z, w); if (!G.imRaum(E, def.raum.umriss)) return false;
  if (t.flach || t.halt === 'decke') return true;
  for (const o of teile.values()) {
    if (o === t || o.weg || o.flach || o.halt !== 'boden' || o.auf === t.id) continue;
    if (y < o.y + o.h - 0.01 && o.y < y + t.h - 0.01 && G.ueberlappt(E, fuss(o))) return false;
  }
  return true;
}
/** Worauf stünde ein kleiner Gegenstand an dieser Stelle? */
function unterlage(t, x, z) {
  let u = null; for (const o of teile.values()) if (o !== t && o.ablage && !o.weg && G.imRaum(G.ecken(x, z, 0.02, 0.02, 0), fuss(o)) && o.y + o.h + t.h < def.raum.hoehe) if (!u || o.y + o.h > u.y + u.h) u = o;
  return u;
}
function versetzen(t, x, z) {
  const dx = x - t.x, dz = z - t.z; for (const k of kinder(t)) { k.x += dx; k.z += dz; setzen(k); } t.x = x; t.z = z; setzen(t);
}
function schiebe(t, x, z) {
  if (t.klein) { const u = unterlage(t, x, z), y = u ? u.y + u.h : 0; if (frei(t, x, z, t.w, y)) { t.auf = u?.id ?? null; t.y = y; versetzen(t, x, z); } return; }
  const p = G.gleiten([t.x, t.z], [x, z], (a, b) => frei(t, a, b));
  // Zieht der Finger deutlich an einem Hindernis vorbei, springt das Möbel auf die freie Stelle dahinter.
  versetzen(t, ...(Math.hypot(p[0] - x, p[1] - z) > 0.5 && frei(t, x, z) ? [x, z] : p));
}
function anWand(t, i, punkt) {
  const w = raum.waende[i], s = (punkt.x - w.a[0]) * w.u[0] + (punkt.z - w.a[1]) * w.u[1]; if (t.b > w.laenge) return;
  const u = Math.min(w.laenge - t.b / 2, Math.max(t.b / 2, s)), y = Math.min(def.raum.hoehe - t.h, Math.max(0.05, punkt.y - t.h / 2));
  for (const o of def.raum.oeffnungen || []) if (o.wand === i && u + t.b / 2 > o.von && u - t.b / 2 < o.von + o.breite && y + t.h > o.unten && y < o.unten + o.hoehe) return;
  Object.assign(t, { x: w.a[0] + w.u[0] * u + w.n[0] * (t.t / 2 + 0.002), z: w.a[1] + w.u[1] * u + w.n[1] * (t.t / 2 + 0.002), y, w: w.winkel }); setzen(t);
}
function drehen(t, d) {
  const w = t.w + d, p = G.freierPlatz([t.x, t.z], (x, z) => frei(t, x, z, w), 0.6, 0.05); if (!p) return hinweis('Hier ist kein Platz zum Drehen.');
  merken(); for (const k of kinder(t)) { const a = k.x - t.x, b = k.z - t.z, c = Math.cos(d), s = Math.sin(d); k.x = t.x + a * c + b * s; k.z = t.z - a * s + b * c; k.w += d; setzen(k); }
  t.w = w; versetzen(t, ...p); fertig();
}
function schalte(t, an = !t.an) { t.an = an; t.g.userData.schalten?.(an); neuZeichnen(); }

// ---------- Anordnung sichern und Rückgängig ----------
const stand = () => JSON.stringify({ version: 1, abend, tueren: raum.tueren.map((t) => t.offen), massstab: { faktor: massstab.faktor, bestaetigt: massstab.bestaetigt }, ...(raumEigen ? { raum: raumDaten() } : {}), teile: Object.fromEntries([...teile.values()].map((t) => [t.id, { x: +t.x.toFixed(4), y: +t.y.toFixed(4), z: +t.z.toFixed(4), w: +t.w.toFixed(4), an: t.an, weg: t.weg, auf: t.auf, ...(t.eigen ? { m: t.eigen } : {}), ...(t.extra ? { d: t.d } : {}) }])) });
async function herstellen(json) {
  const s = JSON.parse(json); if (JSON.stringify(s.raum) !== (raumEigen ? JSON.stringify(raumDaten()) : undefined)) { raumSetzen(s.raum ?? raumUrsprung); raumEigen = !!s.raum; }
  for (const [id, v] of Object.entries(s.teile)) { let t = teile.get(id); if (!t && v.d) { try { t = await anlegen(v.d, true); } catch { continue; } } if (t) { const { an, d, m, ...lage } = v; Object.assign(t, lage); massSetzen(t, m); setzen(t); schalte(t, an); } }
  for (const t of teile.values()) if (t.extra && !s.teile[t.id]) { if (gewaehlt === t) waehle(null); szene.remove(t.g); teile.delete(t.id); neuZeichnen(true); }
  if (gewaehlt?.weg) waehle(null); else waehle(gewaehlt); raum.tueren.forEach((t, i) => { if (s.tueren && i in s.tueren) tuerStellen(t, s.tueren[i]); }); tageszeit(s.abend);
}
function tuerStellen(t, offen) { t.offen = offen; t.stelle(offen); neuZeichnen(true); }
function merken() { verlauf.push(stand()); if (verlauf.length > 60) verlauf.shift(); $('rueckgaengig').disabled = false; }
function fertig() { speichern(stand()); if (gewaehlt) waehle(gewaehlt); }
$('rueckgaengig').onclick = async () => { const s = verlauf.pop(); if (!s) return; await herstellen(s); speichern(stand()); $('rueckgaengig').disabled = !verlauf.length; };

// ---------- Auswahl mit Zollstock-Rahmen ----------
const rahmen = new THREE.LineSegments(new THREE.BufferGeometry(), new THREE.LineBasicMaterial({ color: '#f5c518', depthTest: false, transparent: true })); rahmen.renderOrder = 9; rahmen.visible = false; rahmen.raycast = () => {}; szene.add(rahmen);
function waehle(t) {
  gewaehlt = t; document.body.classList.toggle('gewaehlt', !!t); $('wahl').hidden = !t; rahmen.visible = !!t; neuZeichnen(); if (!t) return masseZu();
  const P = [], b = t.b / 2 + 0.02, d = t.t / 2 + 0.02;
  for (const s of [-1, 1]) {
    P.push(-b, 0, s * d, b, 0, s * d, s * b, 0, -d, s * b, 0, d);
    // Teilstriche alle 10 cm, halbe Meter länger
    for (let i = 0; i * 0.1 <= t.b; i++) { const l = i % 5 ? 0.04 : 0.09, x = -t.b / 2 + i * 0.1; P.push(x, 0, s * d, x, 0, s * (d + l)); }
    for (let i = 0; i * 0.1 <= t.t; i++) { const l = i % 5 ? 0.04 : 0.09, z = -t.t / 2 + i * 0.1; P.push(s * b, 0, z, s * (b + l), 0, z); }
  }
  rahmen.geometry.dispose(); rahmen.geometry = new THREE.BufferGeometry().setAttribute('position', new THREE.Float32BufferAttribute(P, 3)); t.g.add(rahmen); rahmen.scale.set(1 / t.g.scale.x, 1 / t.g.scale.y, 1 / t.g.scale.z); rahmen.position.y = 0.02 / t.g.scale.y;
  const cm = (v) => Math.round(v * 100); $('wname').textContent = t.d.name; $('wmass').textContent = `${cm(t.b)} × ${cm(t.h)} × ${cm(t.t)} cm (B × H × T)${t.eigen ? ', eigene Maße' : t.d.geschaetzt ? ', geschätzt' : ''}`;
  if (masseFuer !== t) masseZu();
  $('links').hidden = $('rechts').hidden = t.halt === 'wand'; $('schalten').hidden = !t.g.userData.schalten; $('schalten').textContent = t.an ? 'Ausschalten' : 'Einschalten';
}
// ---------- Eigene Maße für jeden Gegenstand ----------
let masseFuer = null; const MF = ['mb', 'mh', 'mt'];
function masseZu() { masseFuer = null; $('masse').hidden = true; $('massauf').setAttribute('aria-expanded', false); }
function masseZeigen(t) { masseFuer = t; [t.b, t.h, t.t].forEach((v, i) => { $(MF[i]).value = (Math.round(v * 1000) / 10).toLocaleString('de-DE', { useGrouping: false }); }); $('masse').hidden = false; $('mzurueck').hidden = !t.eigen; $('mok').disabled = false; $('massauf').setAttribute('aria-expanded', true); }
const masseLesen = () => MF.map((f) => { const v = Number($(f).value.trim().replace(',', '.')) / 100; return v >= 0.002 && v <= 6 ? v : null; });
function masseUebernehmen(m) {
  const t = gewaehlt, s = stand(), alt = t.eigen, w = raum.waende; const dh = massSetzen(t, m);
  const zurueck = (text) => { massSetzen(t, alt); setzen(t); waehle(t); hinweis(text); };
  if (t.y + t.h > def.raum.hoehe + 0.005 && t.halt !== 'decke') return zurueck(`Zu hoch: Der Raum ist ${Math.round(def.raum.hoehe * 100)} cm hoch.`);
  if (t.halt === 'wand') { // an derselben Wand halten, die Tiefe wächst in den Raum
    const i = w.map((x, k) => [Math.abs((t.x - x.a[0]) * x.n[0] + (t.z - x.a[1]) * x.n[1]) + (Math.cos(t.w - x.winkel) > 0.99 ? 0 : 99), k]).sort((a, b) => a[0] - b[0])[0][1], x = w[i], u = (t.x - x.a[0]) * x.u[0] + (t.z - x.a[1]) * x.u[1];
    if (t.b > x.laenge) return zurueck('Dafür ist die Wand zu kurz.'); const v = Math.min(x.laenge - t.b / 2, Math.max(t.b / 2, u)); t.x = x.a[0] + x.u[0] * v + x.n[0] * (t.t / 2 + 0.002); t.z = x.a[1] + x.u[1] * v + x.n[1] * (t.t / 2 + 0.002);
  } else {
    if (t.halt === 'decke') t.y = Math.max(0, t.y - dh); // oben befestigt, wächst nach unten
    const p = G.freierPlatz([t.x, t.z], (a, b) => frei(t, a, b), 1.5, 0.05); if (!p) return zurueck('Mit diesen Maßen passt es hier nicht hin.');
    for (const k of kinder(t)) { k.y += dh; setzen(k); } versetzen(t, ...p);
  }
  verlauf.push(s); $('rueckgaengig').disabled = false; setzen(t); masseZu(); waehle(t); fertig(); hinweis(m ? 'Eigene Maße übernommen.' : 'Ursprüngliche Maße wiederhergestellt.');
}
$('massauf').onclick = () => (masseFuer ? masseZu() : masseZeigen(gewaehlt)); $('mzurueck').onclick = () => masseUebernehmen(null);
$('masse').onsubmit = (e) => { e.preventDefault(); const m = masseLesen(); if (m.every(Boolean)) { document.activeElement?.blur(); masseUebernehmen(m); } };
for (const f of MF) $(f).oninput = () => { $('mok').disabled = !masseLesen().every(Boolean); };
$('wzu').onclick = () => waehle(null); $('links').onclick = () => drehen(gewaehlt, 15 * GRAD); $('rechts').onclick = () => drehen(gewaehlt, -15 * GRAD);
$('schalten').onclick = () => { merken(); schalte(gewaehlt); fertig(); };
$('weg').onclick = () => {
  const t = gewaehlt; merken(); t.weg = true; if (t.an) schalte(t, false); setzen(t);
  for (const k of [...teile.values()].filter((k) => k.auf === t.id)) { k.auf = null; k.y = 0; const p = G.freierPlatz([k.x, k.z], (x, z) => frei(k, x, z)); if (p) versetzen(k, ...p); }
  waehle(null); fertig(); hinweis(`${t.d.name} entfernt. Unter „Möbel hinzufügen“ holst du es zurück.`);
};
/** Holt einen entfernten Gegenstand zurück: an seinen alten Platz oder, falls der belegt ist, auf den nächsten freien. */
function zurueckholen(t) {
  $('lager').close(); const s = stand(), hoehe = (x, z) => { const u = t.klein ? unterlage(t, x, z) : null; return [u ? u.y + u.h : 0, u?.id ?? null]; };
  if (t.halt !== 'wand') {
    const p = G.freierPlatz([t.x, t.z], (x, z) => frei(t, x, z, t.w, t.halt === 'boden' ? hoehe(x, z)[0] : t.y));
    if (!p) return hinweis(`Für ${t.d.name} ist gerade kein Platz frei.`);
    [t.x, t.z] = p; if (t.halt === 'boden') [t.y, t.auf] = hoehe(...p);
  }
  verlauf.push(s); $('rueckgaengig').disabled = false; t.weg = false; setzen(t);
  if (!vonOben) { blick.w = Math.atan2(ort.x - t.x, ort.z - t.z); blick.n = Math.max(-0.7, Math.atan2(t.y + t.h / 2 - AUGE, Math.hypot(t.x - ort.x, t.z - ort.z))); }
  waehle(t); fertig(); hinweis(`${t.d.name} ist wieder da.`);
}

// ---------- Möbel hinzufügen ----------
const VORRAT = [
  ['Kleiderschrank', 'schrank', [1.5, 2.1, 0.6], { farbe: '#eceae4', tueren: 3 }], ['Kommode', 'schrank', [1.2, 0.82, 0.45], { farbe: '#eceae4', front: '#a8733f' }, { ablage: true }], ['Bücherregal', 'regal', [0.8, 2.0, 0.3], { saat: 8 }],
  ['Zweisitzer', 'sofa', [1.65, 0.82, 0.9], { farbe: '#8b8f86' }], ['Sessel', 'sessel', [0.84, 0.82, 0.84], { farbe: '#7b3b34' }], ['Tisch', 'tisch', [1.4, 0.75, 0.8], {}, { ablage: true }], ['Stuhl', 'stuhl', [0.45, 0.86, 0.5], {}], ['Stehlampe', 'stehlampe', [0.42, 1.55, 0.42], {}, { funktion: 'licht' }], ['Zimmerpflanze', 'pflanze', [0.7, 1.2, 0.7], { saat: 4 }],
];
const ausFoto = (m) => ({ name: m.name, masse: m.masse, geschaetzt: m.geschaetzt, bauart: 'foto', ablage: m.masse[1] < 1.3, optionen: { bild: m.bild, farbe: m.farbe } });
async function hinzufuegen(d) {
  $('lager').close(); const vorn = vonOben ? [karte.x, karte.z] : [ort.x - Math.sin(blick.w) * 1.8, ort.z - Math.cos(blick.w) * 1.8];
  const s = stand(); let t;
  try { t = await anlegen({ ...d, id: `neu-${Date.now().toString(36)}`, position: [...[vorn[0], 0, vorn[1]]], drehung: vonOben ? 0 : Math.round(blick.w / GRAD / 90) * 90 }, true); } catch { return hinweis('Dieses Möbel konnte nicht geladen werden.'); }
  let p = null; for (const w of [t.w, t.w + Math.PI / 2]) if ((p = G.freierPlatz(vorn, (x, z) => frei(t, x, z, w)))) { t.w = w; break; }
  if (!p) { szene.remove(t.g); teile.delete(t.id); return hinweis('Dafür ist im Raum kein Platz frei.'); }
  verlauf.push(s); $('rueckgaengig').disabled = false; versetzen(t, ...p); if (t.g.userData.schalten) schalte(t, false); waehle(t); fertig();
}
$('neu').onclick = () => {
  const entfernt = [...teile.values()].filter((t) => t.weg);
  if (!massstab.bestaetigt && !entfernt.length) { aufmassStart(); return hinweis('Leg zuerst den Maßstab fest, damit neue Möbel in der richtigen Größe erscheinen.'); }
  const L = $('liste'); L.replaceChildren(); const cm = (m) => m.map((v) => Math.round(v * 100)).join(' × ') + ' cm';
  const kopf = (t) => { const h = document.createElement('h2'); h.textContent = t; L.append(h); };
  const zeile = (name, masse, bild, f) => { const b = document.createElement('button'), i = document.createElement(bild ? 'img' : 'i'), d = document.createElement('div'), s = document.createElement('span'); if (bild) { i.src = bild; i.alt = ''; } d.append(name); s.textContent = cm(masse); d.append(s); b.append(i, d); b.onclick = f; L.append(b); return i; };
  const knopf = (zeichen, art, titel, text, f) => { const b = document.createElement('button'), i = document.createElement('i'), d = document.createElement('div'), s = document.createElement('span'); i.textContent = zeichen; i.className = art; d.append(titel); s.textContent = text; d.append(s); b.append(i, d); b.onclick = f; L.append(b); };
  if (entfernt.length) { kopf('Aus dem Raum entfernt'); for (const t of entfernt) knopf('↩', 'zurueck', t.d.name, `${cm([t.b, t.h, t.t])}, zurückholen`, () => zurueckholen(t)); }
  $('lager').showModal(); L.scrollTop = 0;
  if (!massstab.bestaetigt) { kopf('Neue Möbel'); return knopf('1 m', 'plus klein', 'Erst Maßstab festlegen', 'Dann erscheinen neue Möbel in der richtigen Größe', () => { $('lager').close(); aufmassStart(); }); }
  kopf('Eigene Möbel');
  if (app?.neuesMoebel) knopf('+', 'plus', 'Neues Möbel aus einem Bild', 'Eigenes Foto oder Produktbild, Maße werden geschätzt', () => app.neuesMoebel());
  else if (!auftrag.moebel.length) { const p = document.createElement('p'); p.textContent = 'Noch keine. In der App legst du sie aus einem Bild und den Maßen an.'; L.append(p); }
  for (const m of auftrag.moebel) zeile(m.name, m.masse, m.bild, () => hinzufuegen(ausFoto(m)));
  kopf('Beispielmöbel'); for (const [name, bauart, masse, optionen, mehr] of VORRAT) zeile(name, masse, null, () => hinzufuegen({ name, bauart, masse, optionen, ...mehr })).style.background = optionen.front || optionen.farbe || '#a8733f';
};
$('lzu').onclick = () => $('lager').close();

// ---------- Tag und Abend, Ansicht ----------
function tageszeit(j) {
  abend = !!j; $('abend').setAttribute('aria-pressed', abend); sonne.visible = !abend; streulicht.intensity = abend ? 0.12 : 0.7; streulicht.color.set(abend ? '#8ea4c8' : '#e8f0f8'); szene.environmentIntensity = abend ? 0.08 : 0.55; himmel.material.color.set(abend ? '#1a2740' : '#ffffff').multiplyScalar(abend ? 0.6 : 2.4); neuZeichnen(true);
}
$('abend').onclick = () => { merken(); tageszeit(!abend); fertig(); if (abend && ![...teile.values()].some((t) => t.an)) hinweis('Tippe eine Lampe an, um sie einzuschalten.'); };
$('oben').onclick = () => { vonOben = !vonOben; $('oben').setAttribute('aria-pressed', vonOben); $('oben').textContent = vonOben ? 'Hineingehen' : 'Von oben'; document.body.classList.toggle('von-oben', vonOben); himmel.visible = !vonOben; neuZeichnen(); };
$('zurueck').onclick = () => (app ? app.zurueck() : history.back()); window.zurueckTaste = () => { if ($('lager').open) $('lager').close(); else if (wandArbeit) waendeEnde(); else if (!$('meldung').hidden) meldungZu(); else if (latte) aufmassEnde(); else if (gewaehlt) waehle(null); else return false; return true; };

const kartenHoehe = () => { if (!wandArbeit) return karte.h; const H = def.raum.hoehe, frei = Math.max(0.35, ($('waende').getBoundingClientRect().top - 60) / innerHeight); return H + (karte.h - H) / frei; };
function kameraSetzen() {
  // Beim Anpassen der Wände bleibt der ganze Grundriss über dem Bedienfeld sichtbar.
  if (vonOben && wandArbeit) { const u = innerHeight - $('waende').getBoundingClientRect().top; kamera.setViewOffset(innerWidth, innerHeight, 0, u / 2 - 28, innerWidth, innerHeight); } else if (kamera.view) kamera.clearViewOffset();
  if (vonOben) { kamera.fov = 45; kamera.position.set(karte.x, kartenHoehe(), karte.z); kamera.up.set(karte.quer ? 1 : 0, 0, karte.quer ? 0 : -1); kamera.lookAt(karte.x, 0, karte.z); }
  else { kamera.fov = innerWidth < innerHeight ? 72 : 58; kamera.position.set(ort.x, AUGE, ort.z); kamera.rotation.set(blick.n, blick.w, 0, 'YXZ'); }
  kamera.updateProjectionMatrix(); kamera.updateMatrixWorld();
}

// ---------- Wände nachbessern ----------
let wandArbeit = null; // { i: gewählte Wand, davor: Ansicht vor dem Öffnen }
const raumDaten = () => { const r = def.raum; return JSON.parse(JSON.stringify({ umriss: r.umriss, hoehe: r.hoehe, oeffnungen: r.oeffnungen || [], wandbilder: r.wandbilder || [], luecken: r.luecken || [] })); };
const wandLinien = new THREE.Group(); wandLinien.visible = false; szene.add(wandLinien);
const linienStoff = (farbe) => new THREE.MeshBasicMaterial({ color: farbe, depthTest: false, transparent: true, toneMapped: false }), wandStoffe = [linienStoff('#f4f6f8'), linienStoff('#f5c518')], wandKoerper = new THREE.BoxGeometry(1, 0.02, 1);
function raumBauen() {
  const offen = raum?.tueren.map((t) => t.offen); if (raum) { szene.remove(raum.gruppe); raum.gruppe.traverse((o) => { o.geometry?.dispose(); o.material?.map?.dispose(); o.material?.dispose(); }); }
  raum = baueRaum({ ...def.raum, fertig: () => neuZeichnen() }, (d) => new URL(d, wurzel).href); szene.add(raum.gruppe); offen?.forEach((o, i) => raum.tueren[i] && tuerStellen(raum.tueren[i], o)); neuZeichnen(true);
}
function raumSetzen(r) { Object.assign(def.raum, structuredClone(r)); raumBauen(); if (renderer.domElement.width) groesse(); if (wandArbeit) { if (wandArbeit.i >= def.raum.umriss.length) wandArbeit.i = -1; wandWaehlen(wandArbeit.i); } }
function linienZeigen(umriss, i) {
  wandLinien.clear(); G.waende(umriss).forEach((w, k) => { const m = new THREE.Mesh(wandKoerper, wandStoffe[+(k === i)]); m.scale.set(w.laenge + 0.05, 1, k === i ? 0.13 : 0.05); m.position.set((w.a[0] + w.b[0]) / 2, def.raum.hoehe + 0.05, (w.a[1] + w.b[1]) / 2); m.rotation.y = w.winkel; m.renderOrder = k === i ? 8 : 7; m.raycast = () => {}; wandLinien.add(m); }); neuZeichnen();
}
const cmText = (v) => (Math.round(v * 1000) / 10).toLocaleString('de-DE', { useGrouping: false });
function wandWaehlen(i) {
  wandArbeit.i = i; linienZeigen(def.raum.umriss, i); $('waform').hidden = i < 0; $('waname').textContent = i < 0 ? 'Wände anpassen' : 'Gewählte Wand'; const L = def.raum.luecken || [];
  if (i < 0) { $('wainfo').textContent = L.length ? 'Tippe eine gelb gestreifte Wand an und zieh sie an ihren Platz.' : 'Tippe eine Wand an und zieh sie an ihren Platz.'; return; }
  $('wainfo').textContent = L.some((l) => l.wand === i) ? 'Ein Teil davon war nicht zu sehen. Zieh die Wand zurecht oder bestätige sie.' : 'Ziehen verschiebt sie. Teilen macht daraus zwei Stücke, zum Beispiel für eine Nische.';
  $('walaenge').value = cmText(raum.waende[i].laenge); $('wahoehe').value = cmText(def.raum.hoehe); $('wastimmt').hidden = !L.some((l) => l.wand === i); $('waok').disabled = true;
}
/** Setzt einen geänderten Umriss samt allem, was an den Wänden hängt. `erledigt`: Wand, deren Lücken damit geklärt sind. */
function umrissSetzen(neu, bewegt = -1, erledigt = bewegt) {
  const r = def.raum, alt = r.umriss, W = raum.waende; if (!G.gueltig(neu.umriss, alt)) { hinweis('So überschneiden sich Wände.'); return false; }
  const O = G.mitnehmen(r.oeffnungen || [], alt, neu); if (O.length < (r.oeffnungen || []).length) { hinweis('Dort ist eine Tür oder ein Fenster im Weg.'); return false; }
  const s = stand(), haengt = [...teile.values()].filter((t) => t.halt === 'wand').map((t) => [t, W.map((w, i) => { const u = (t.x - w.a[0]) * w.u[0] + (t.z - w.a[1]) * w.u[1]; return [Math.abs((t.x - w.a[0]) * w.n[0] + (t.z - w.a[1]) * w.n[1]) + (Math.cos(t.w - w.winkel) > 0.99 && u > -0.05 && u < w.laenge + 0.05 ? 0 : 99), i]; }).sort((a, b) => a[0] - b[0])[0][1]]);
  const luecken = G.mitnehmen((r.luecken || []).filter((l) => l.wand !== erledigt).map((l) => ({ ...l, breite: l.bis - l.von })), alt, neu).map(({ breite, ...l }) => ({ ...l, bis: l.von + breite }));
  const bilder = neu.herkunft.flatMap((h, k) => (r.wandbilder || []).filter((b) => b.wand === h).map((b) => ({ ...b, wand: k })));
  Object.assign(r, { umriss: neu.umriss, oeffnungen: O, luecken, wandbilder: bilder }); raumEigen = true; raumBauen();
  if (bewegt >= 0) { const k = neu.herkunft.indexOf(bewegt), w = raum.waende[k], v = W[bewegt]; if (w) { const d = (w.a[0] - v.a[0]) * v.n[0] + (w.a[1] - v.a[1]) * v.n[1]; for (const [t, i] of haengt) if (i === bewegt) { t.x += v.n[0] * d; t.z += v.n[1] * d; setzen(t); } } }
  // Was jetzt draußen stünde, rückt auf den nächsten freien Platz.
  for (const t of teile.values()) if (!t.weg && t.halt === 'boden' && !t.auf && !G.imRaum(fuss(t), r.umriss)) { const p = G.freierPlatz([t.x, t.z], (x, z) => frei(t, x, z)); if (p) versetzen(t, ...p); }
  if (!G.imRaum(G.ecken(ort.x, ort.z, 0.3, 0.3, 0), r.umriss)) { const p = G.freierPlatz([ort.x, ort.z], begehbar); if (p) [ort.x, ort.z] = p; }
  verlauf.push(s); $('rueckgaengig').disabled = false; groesse(); speichern(stand()); return true;
}
function waendeStart(ausMeldung = false) {
  waehle(null); wandArbeit = { i: -1, davor: vonOben, danach: ausMeldung }; if (!vonOben) $('oben').click(); document.body.classList.add('waende'); $('waende').hidden = false; wandLinien.visible = true;
  const l = def.raum.luecken?.[0]; wandWaehlen(l ? l.wand : -1);
}
function waendeEnde() { const zurueck = !wandArbeit.davor, { danach } = wandArbeit; wandArbeit = null; wandLinien.visible = false; $('waende').hidden = true; document.body.classList.remove('waende'); if (zurueck && vonOben) $('oben').click(); neuZeichnen(); if (danach && !massstab.bestaetigt) aufmassStart(); }
$('wandauf').onclick = () => waendeStart(); $('wazu').onclick = waendeEnde;
$('wastimmt').onclick = () => { const i = wandArbeit.i; if (umrissSetzen({ umriss: def.raum.umriss, herkunft: def.raum.umriss.map((_, k) => k) }, -1, i)) { const l = def.raum.luecken[0]; wandWaehlen(l ? l.wand : -1); hinweis(l ? 'Bestätigt. Hier fehlt noch ein Stück.' : 'Alle Wände bestätigt.'); } };
$('wateilen').onclick = () => {
  const i = wandArbeit.i, l = raum.waende[i].laenge, belegt = (s) => (def.raum.oeffnungen || []).some((o) => o.wand === i && s > o.von - 0.05 && s < o.von + o.breite + 0.05); if (l < 0.6) return hinweis('Diese Wand ist zu kurz zum Teilen.');
  const luecke = (def.raum.luecken || []).find((x) => x.wand === i), wunsch = luecke ? [luecke.von, luecke.bis] : [], s = [...wunsch, ...[0.5, 0.4, 0.6, 0.3, 0.7].map((q) => l * q)].find((x) => x > 0.25 && x < l - 0.25 && !belegt(x)); if (s === undefined) return hinweis('Zwischen Türen und Fenstern ist kein Platz zum Teilen.');
  if (umrissSetzen(G.wandTeilen(def.raum.umriss, i, s), -1, luecke ? -1 : i)) { wandWaehlen(luecke && luecke.von > 0.25 && s === luecke.von ? i + 1 : i); hinweis('Geteilt. Jetzt lassen sich beide Stücke einzeln ziehen.'); }
};
const wandZahl = (id, von, bis) => { const v = Number($(id).value.trim().replace(',', '.')) / 100; return v >= von && v <= bis ? v : null; };
for (const id of ['walaenge', 'wahoehe']) $(id).oninput = () => { $('waok').disabled = !(wandZahl('walaenge', 0.1, 30) && wandZahl('wahoehe', 1.5, 8)); };
$('waform').onsubmit = (e) => {
  e.preventDefault(); const l = wandZahl('walaenge', 0.1, 30), h = wandZahl('wahoehe', 1.5, 8), i = wandArbeit.i, n = def.raum.umriss.length; if (!l || !h) return; document.activeElement?.blur();
  if (Math.abs(h - def.raum.hoehe) > 0.0006) {
    const zuHoch = [...teile.values()].find((t) => !t.weg && t.halt !== 'decke' && t.y + t.h > h); if (zuHoch) return hinweis(`Zu niedrig: ${zuHoch.d.name} passt dann nicht mehr hinein.`); if ((def.raum.oeffnungen || []).some((o) => o.unten + o.hoehe > h)) return hinweis('Zu niedrig für Türen und Fenster.');
    merken(); const d = h - def.raum.hoehe; def.raum.hoehe = h; raumEigen = true; for (const t of teile.values()) if (t.halt === 'decke') { t.y = Math.max(0, t.y + d); setzen(t); } raumBauen(); speichern(stand());
  }
  const dl = l - raum.waende[i].laenge;
  if (Math.abs(dl) > 0.0006) { // Die Länge ändert sich, indem die nächste Wand mitgeht.
    const nach = (i + 1) % n, w = raum.waende[i], v = raum.waende[nach], q = v.n[0] * w.u[0] + v.n[1] * w.u[1]; if (Math.abs(q) < 0.2) return hinweis('Zieh hier lieber das Nachbarstück an seinen Platz.');
    if (!umrissSetzen(G.wandVersetzen(def.raum.umriss, nach, dl * q), nach, -1)) return;
  }
  wandWaehlen(Math.min(i, def.raum.umriss.length - 1)); hinweis('Maße übernommen.');
};
function wandGriff(e) { treffer(e, []); const p = ebene(def.raum.hoehe); return p && [p.x, p.z]; }
function wandZiehen(e) {
  const p = wandGriff(e); if (!p) return; const w = raum.waende[geste.wand]; geste.d = (p[0] - geste.von[0]) * w.n[0] + (p[1] - geste.von[1]) * w.n[1];
  // An der Flucht anderer Wände einrasten
  for (const v of raum.waende) if (Math.abs(v.u[0] * w.n[0] + v.u[1] * w.n[1]) < 0.02) { const s = (v.a[0] - w.a[0]) * w.n[0] + (v.a[1] - w.a[1]) * w.n[1]; if (Math.abs(s) > 0.001 && Math.abs(geste.d - s) < 0.06) geste.d = s; }
  const neu = G.wandVersetzen(def.raum.umriss, geste.wand, geste.d); if (G.gueltig(neu.umriss, def.raum.umriss)) { geste.neu = neu; linienZeigen(neu.umriss, neu.herkunft.indexOf(geste.wand)); }
}

// ---------- Meldung: Hier war keine Wand zu sehen ----------
function meldungZeigen() {
  const L = def.raum.luecken, m = L.reduce((s, l) => s + l.bis - l.von, 0).toLocaleString('de-DE', { maximumFractionDigits: 1 });
  $('mtext').textContent = `${L.length === 1 ? 'An einer Stelle war' : `An ${L.length} Stellen war`} auf deinen Aufnahmen keine Wand zu erkennen, zusammen etwa ${m} m. Die Wand ist dort nur vermutet und gelb gestreift.`; $('mfilmen').hidden = !app; $('meldung').hidden = false; document.body.classList.add('meldung');
  const l = L.reduce((a, b) => (b.bis - b.von > a.bis - a.von ? b : a)), w = raum.waende[l.wand], s = (l.von + l.bis) / 2; blick.w = Math.atan2(ort.x - w.a[0] - w.u[0] * s, ort.z - w.a[1] - w.u[1] * s); blick.n = -0.1; neuZeichnen();
}
function meldungZu(weiter = true) { $('meldung').hidden = true; document.body.classList.remove('meldung'); if (weiter && !massstab.bestaetigt) aufmassStart(); }
$('mspaeter').onclick = () => meldungZu(); $('mfilmen').onclick = () => app.zurueck(); $('mwaende').onclick = () => { meldungZu(false); waendeStart(true); };

// ---------- Aufmaß: eine Messlatte im Raum, deren Enden der Nutzer zieht ----------
let latte = null;
const stab = new THREE.Group(); stab.visible = false; szene.add(stab);
const abschnitt = new THREE.CylinderGeometry(0.011, 0.011, 1, 12), gelb = new THREE.MeshBasicMaterial({ color: '#f5c518', depthTest: false, transparent: true, toneMapped: false }), dunkel = new THREE.MeshBasicMaterial({ color: '#17202b', depthTest: false, transparent: true, toneMapped: false });
const zahl = (v) => v.toLocaleString('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
function latteZeichnen() {
  const l = S.meter($('alaenge').value), a = new THREE.Vector3(...latte.p[0]), b = new THREE.Vector3(...latte.p[1]), d = a.distanceTo(b), n = l ? Math.min(60, Math.max(2, Math.round(l * 10))) : 10;
  stab.clear(); stab.position.copy(a); if (d > 0.001) stab.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), b.clone().sub(a).normalize());
  for (let i = 0; i < n; i++) { const m = new THREE.Mesh(abschnitt, i % 2 ? dunkel : gelb); m.scale.y = d / n; m.position.y = (d * (i + 0.5)) / n; m.renderOrder = 8; stab.add(m); }
  // Folgen sofort zeigen: An Raumhöhe und Tür merkt man am schnellsten, ob es stimmt.
  const f = l && d > 0.05 ? l / d : null, tuer = (def.raum.oeffnungen || []).find((o) => o.art === 'tuer'); $('aok').disabled = !f; $('latte').textContent = l ? `${l.toLocaleString('de-DE')} m` : '?';
  $('afolge').textContent = f ? `Raumhöhe dann ${zahl(def.raum.hoehe * f)} m${tuer ? `, Tür ${zahl(tuer.hoehe * f)} m hoch` : ''}` : 'Bitte eine Länge zwischen 0,05 und 30 m eintragen.'; neuZeichnen();
}
function aufmassStelle(i) {
  const v = latte.orte[i % latte.orte.length]; latte.i = i; latte.p = [[...v.a], [...v.b]]; $('alaenge').value = String(v.laenge).replace('.', ',');
  // So hinstellen, dass die Latte gut zu sehen ist: ihr gegenüber, soweit der Raum es zulässt.
  for (const [q, s] of [2.6, 2.2, 1.8, 1.4, 1].flatMap((q) => [0, 0.5, -0.5, 1, -1].map((s) => [q, s]))) { const x = v.a[0] + v.normale[0] * q - v.normale[1] * s, z = v.a[2] + v.normale[1] * q + v.normale[0] * s; if (begehbar(x, z)) { ort.x = x; ort.z = z; break; } }
  blick.w = Math.atan2(ort.x - v.blick[0], ort.z - v.blick[1]); blick.n = Math.atan2(0.15 - AUGE, Math.hypot(ort.x - v.a[0], ort.z - v.a[2]));   $('agrund').textContent = `Vorschlag ${v.ort}${massstab.bestaetigt || !massstab.grund.length ? '' : `, geschätzt aus ${massstab.grund.join(' und ')}`}`; latteZeichnen();
}
function aufmassStart() {
  waehle(null); if (vonOben) $('oben').click(); const orte = S.vorschlaege(def, (x, z) => [...teile.values()].some((t) => !t.weg && !t.flach && t.halt === 'boden' && G.ueberlappt(G.ecken(x, z, 0.1, 0.1, 0), fuss(t))));
  latte = { orte: orte.length ? orte : S.vorschlaege(def), davor: { ...ort, ...blick } }; stab.visible = true; $('aufmass').hidden = false; document.body.classList.add('aufmass'); $('aandere').hidden = latte.orte.length < 2; aufmassStelle(0);
}
function aufmassEnde() {
  ort.x = latte.davor.x; ort.z = latte.davor.z; blick.w = latte.davor.w; blick.n = latte.davor.n;
  latte = null; stab.visible = false; $('aufmass').hidden = true; document.body.classList.remove('aufmass'); for (const g of document.querySelectorAll('.griff,#latte')) g.hidden = true; neuZeichnen();
}
$('massstab').onclick = aufmassStart; $('azu').onclick = aufmassEnde; $('aandere').onclick = () => aufmassStelle(latte.i + 1); $('alaenge').oninput = latteZeichnen;
$('aok').onclick = () => {
  const f = S.meter($('alaenge').value) / S.strecke(...latte.p); massstab.bestaetigt = true;
  if (Math.abs(f - 1) < 0.002) { speichern(stand()); aufmassEnde(); return hinweis('Maßstab übernommen.'); }
  massstab.faktor *= f; speichern(JSON.stringify(S.skaliereAnordnung(JSON.parse(stand()), f))); location.reload(); // Raum in der neuen Größe frisch aufbauen
};
for (const g of document.querySelectorAll('.griff')) {
  let ab = null; const k = +g.dataset.ende;
  g.addEventListener('pointerdown', (e) => { g.setPointerCapture(e.pointerId); ab = [g.x - e.clientX, g.y - e.clientY]; });
  g.addEventListener('pointermove', (e) => { if (!ab) return; const h = treffer({ clientX: e.clientX + ab[0], clientY: e.clientY + ab[1] }, [raum.boden, ...raum.wandNetze, ...[...teile.values()].filter((t) => !t.weg).map((t) => t.g)])[0]; if (h) { latte.p[k] = h.point.toArray(); latteZeichnen(); } });
  for (const a of ['pointerup', 'pointercancel']) g.addEventListener(a, () => { ab = null; });
}
function griffeSetzen() {
  const P = latte.p.map((p) => new THREE.Vector3(...p)), M = P[0].clone().add(P[1]).multiplyScalar(0.5);
  [[document.querySelector('[data-ende="0"]'), P[0]], [document.querySelector('[data-ende="1"]'), P[1]], [$('latte'), M]].forEach(([el, p], i) => { const v = p.clone().project(kamera); el.hidden = v.z > 1; el.x = ((v.x + 1) / 2) * innerWidth; el.y = ((1 - v.y) / 2) * innerHeight; el.style.transform = `translate(${el.x + (i === 2 ? 20 : 0)}px,${el.y - (i === 2 ? 14 : 0)}px)`; });
}

function groesse() {
  renderer.setSize(innerWidth, innerHeight, false); kamera.aspect = innerWidth / innerHeight;
  const xs = def.raum.umriss.map((p) => p[0]), zs = def.raum.umriss.map((p) => p[1]), b = Math.max(...xs) - Math.min(...xs) + 1, t = Math.max(...zs) - Math.min(...zs) + 1;
  karte.quer = b > t !== innerWidth > innerHeight; const [sb, sh] = karte.quer ? [t, b] : [b, t]; // Grundriss passend zum Bildschirm drehen
  karte.h = def.raum.hoehe + Math.max(sh * 1.12, sb / kamera.aspect) / 2 / Math.tan(22.5 * GRAD); neuZeichnen();
}

// ---------- Gesten ----------
const strahl = new THREE.Raycaster(), zeiger = new Map(); let geste = null;
function treffer(e, ziele) { strahl.setFromCamera(new THREE.Vector2((e.clientX / innerWidth) * 2 - 1, 1 - (e.clientY / innerHeight) * 2), kamera); return strahl.intersectObjects(ziele, true); }
function teilUnter(e) {
  const T = treffer(e, [...[...teile.values()].filter((t) => !t.weg).map((t) => t.g), ...raum.wandNetze, ...raum.tueren.map((t) => t.gruppe)]).find((h) => h.object.visible);
  if (T?.object.userData.tuer !== undefined) return { tuer: raum.tueren[T.object.userData.tuer] };
  return T?.object.userData.teil ? { t: teile.get(T.object.userData.teil), punkt: T.point } : null; }
const ebene = (h) => { const p = new THREE.Vector3(); return strahl.ray.intersectPlane(new THREE.Plane(new THREE.Vector3(0, 1, 0), -h), p); };
const B = $('bild');
B.addEventListener('pointerdown', (e) => {
  try { B.setPointerCapture(e.pointerId); } catch { /* egal */ } zeiger.set(e.pointerId, e);
  if (zeiger.size === 2) { const [a, b] = [...zeiger.values()]; if (!geste?.bewegt || geste.wand !== undefined) geste = null; if (wandArbeit) wandWaehlen(wandArbeit.i); if (vonOben) geste = { art: 'zoom', d: Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY), h: karte.h, bewegt: true }; return; }
  if (wandArbeit) {
    const p = wandGriff(e), px = (2 * Math.tan(22.5 * GRAD) * (kartenHoehe() - def.raum.hoehe)) / innerHeight, n = p && G.naechsteWand(def.raum.umriss, p); geste = { art: 'wand', x: e.clientX, y: e.clientY, x0: e.clientX, y0: e.clientY, bewegt: false };
    if (n && n.abstand < 32 * px) { geste.wand = n.wand; geste.von = p; if (n.wand !== wandArbeit.i) wandWaehlen(n.wand); } return;
  }
  const u = latte ? null : teilUnter(e); geste = { art: 'blick', x: e.clientX, y: e.clientY, x0: e.clientX, y0: e.clientY, u, bewegt: false };
  if (u?.t && (u.t === gewaehlt || (vonOben && !u.t.flach))) { const h = Math.min(u.punkt.y, AUGE - 0.25); treffer(e, []); const p = ebene(vonOben ? u.punkt.y : h); geste.art = 'ziehen'; geste.hoehe = vonOben ? u.punkt.y : h; geste.ab = p ? [u.t.x - p.x, u.t.z - p.z] : [0, 0]; }
});
B.addEventListener('pointermove', (e) => {
  if (!zeiger.has(e.pointerId)) return; zeiger.set(e.pointerId, e); if (!geste) return;
  if (geste.art === 'zoom') { if (zeiger.size < 2) return; const [a, b] = [...zeiger.values()]; karte.h = Math.min(30, Math.max(4, (geste.h * geste.d) / Math.max(20, Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY)))); return neuZeichnen(); }
  if (!geste.bewegt && Math.hypot(e.clientX - geste.x0, e.clientY - geste.y0) < 8) return;
  const erst = !geste.bewegt; geste.bewegt = true; const dx = e.clientX - geste.x, dy = e.clientY - geste.y; geste.x = e.clientX; geste.y = e.clientY;
  if (geste.wand !== undefined) return wandZiehen(e);
  if (geste.art === 'ziehen') {
    const t = geste.u.t; if (erst) { merken(); if (gewaehlt !== t) waehle(t); }
    if (t.halt === 'wand') { const h = treffer(e, raum.wandNetze)[0]; if (h) anWand(t, h.object.userData.wand, h.point); return; }
    treffer(e, []); const p = ebene(geste.hoehe); if (p && Math.hypot(p.x - kamera.position.x, p.z - kamera.position.z) < 25) schiebe(t, p.x + geste.ab[0], p.z + geste.ab[1]);
  } else if (vonOben) { const m = (2 * karte.h * Math.tan(22.5 * GRAD)) / innerHeight; if (karte.quer) { karte.z -= dx * m; karte.x += dy * m; } else { karte.x -= dx * m; karte.z -= dy * m; } }
  else { const m = (kamera.fov * GRAD) / innerHeight; blick.w += dx * m; blick.n = Math.min(1.3, Math.max(-1.3, blick.n + dy * m)); }
  neuZeichnen();
});
function los(e) {
  if (!zeiger.delete(e.pointerId) || !geste) return;
  if (geste.art === 'zoom') { geste = null; return; }
  if (geste.art === 'wand') {
    const g = geste; geste = null; if (g.neu && e.type === 'pointerup' && umrissSetzen(g.neu, g.wand)) wandWaehlen(g.neu.herkunft.indexOf(g.wand)); else if (g.wand !== undefined) wandWaehlen(wandArbeit.i); else if (!g.bewegt) wandWaehlen(-1); return;
  }
  if (geste.art === 'ziehen' && geste.bewegt) fertig(); else if (!geste.bewegt && e.type === 'pointerup') { const u = geste.u; if (u?.tuer) { merken(); tuerStellen(u.tuer, !u.tuer.offen); fertig(); } else waehle(u?.t ?? null); }
  geste = null;
}
B.addEventListener('pointerup', los); B.addEventListener('pointercancel', los);

// ---------- Gehen: Joystick und Tastatur ----------
const gang = { x: 0, z: 0 }, tasten = new Set(), stick = $('stick'), knopf = stick.firstElementChild;
function stickZug(e) { const r = stick.getBoundingClientRect(); let x = (e.clientX - r.left - r.width / 2) / 44, y = (e.clientY - r.top - r.height / 2) / 44; const l = Math.max(1, Math.hypot(x, y)); gang.x = x / l; gang.z = y / l; knopf.style.transform = `translate(${gang.x * 34}px,${gang.z * 34}px)`; neuZeichnen(); }
stick.addEventListener('pointerdown', (e) => { stick.setPointerCapture(e.pointerId); stickZug(e); }); stick.addEventListener('pointermove', (e) => { if (stick.hasPointerCapture(e.pointerId)) stickZug(e); });
for (const a of ['pointerup', 'pointercancel']) stick.addEventListener(a, () => { gang.x = gang.z = 0; knopf.style.transform = ''; });
addEventListener('keydown', (e) => { tasten.add(e.key.toLowerCase()); neuZeichnen(); }); addEventListener('keyup', (e) => tasten.delete(e.key.toLowerCase())); addEventListener('blur', () => tasten.clear());
function begehbar(x, z) {
  const E = G.ecken(x, z, 0.36, 0.36, 0); if (!G.imRaum(E, def.raum.umriss)) return false;
  for (const o of teile.values()) if (!o.weg && !o.flach && o.halt === 'boden' && o.y < 1 && G.ueberlappt(E, fuss(o))) return false; return true;
}
function gehen(dt) {
  const x = gang.x + (tasten.has('d') || tasten.has('arrowright')) - (tasten.has('a') || tasten.has('arrowleft')), z = gang.z + (tasten.has('s') || tasten.has('arrowdown')) - (tasten.has('w') || tasten.has('arrowup'));
  if (vonOben || (!x && !z)) return false; const c = Math.cos(blick.w), s = Math.sin(blick.w), v = 1.5 * dt, ziel = [ort.x + (x * c + z * s) * v, ort.z + (z * c - x * s) * v];
  // Steht man in einem Möbel (etwa nach dem Umräumen), darf man heraus.
  const p = begehbar(ort.x, ort.z) ? G.gleiten([ort.x, ort.z], ziel, begehbar) : G.imRaum(G.ecken(...ziel, 0.3, 0.3, 0), def.raum.umriss) ? ziel : [ort.x, ort.z]; [ort.x, ort.z] = p; return true;
}

let zuvor = 0, tvZuvor = 0;
function takt(ms) {
  const dt = Math.min(0.05, (ms - zuvor) / 1000); zuvor = ms; if (gehen(dt)) schmutzig = true;
  if (ms - tvZuvor > 60) { tvZuvor = ms; for (const t of teile.values()) if (t.an && !t.weg && t.g.userData.takt) { t.g.userData.takt(ms / 1000); schmutzig = true; } }
  if (schmutzig) { schmutzig = false; kameraSetzen(); renderer.render(szene, kamera); if (latte) griffeSetzen(); }
}

// ---------- Start ----------
async function start() {
  wurzel = new URL(auftrag.szene, location.href).href; def = await (await fetch(wurzel, { cache: 'no-store' })).json(); if (def.version !== 1) throw new Error('unbekannte Fassung');
  // Aus Bildern umgewandelte Räume tragen "massstab": "offen" und werden erst einmal geschätzt.
  if (def.massstab === 'offen') { const s = def.massstabGrund ? { faktor: 1, grund: def.massstabGrund } : S.schaetzen(def); massstab = { faktor: s.faktor, bestaetigt: false, grund: s.grund }; }
  if (auftrag.anordnung?.massstab) Object.assign(massstab, auftrag.anordnung.massstab); ankern(def.raum); def.raum.luecken = (def.hinweise || []).filter((h) => h.art === 'wand').map(({ wand, von, bis }) => ({ wand, von, bis })); def = S.skaliere(def, massstab.faktor);
  raumUrsprung = raumDaten(); if (auftrag.anordnung?.raum) { Object.assign(def.raum, structuredClone(auftrag.anordnung.raum)); raumEigen = true; }
  $('titel').textContent = auftrag.name || def.name; raumBauen();
  if (def.raum.huelle) { const h = (await gltf.loadAsync(new URL(def.raum.huelle, wurzel).href)).scene; h.scale.setScalar(massstab.faktor); h.traverse((o) => { if (o.isMesh) o.receiveShadow = true; }); szene.add(h); raum.gruppe.visible = false; }
  const xs = def.raum.umriss.map((p) => p[0]), zs = def.raum.umriss.map((p) => p[1]), mx = (Math.min(...xs) + Math.max(...xs)) / 2, mz = (Math.min(...zs) + Math.max(...zs)) / 2, r = Math.hypot(Math.max(...xs) - mx, Math.max(...zs) - mz) + 0.5;
  const f = (def.raum.oeffnungen || []).filter((o) => o.art === 'fenster').sort((a, b) => b.breite * b.hoehe - a.breite * a.hoehe)[0], n = f ? raum.waende[f.wand].n : [1, 0.3];
  sonne.target.position.set(mx, 0.6, mz); sonne.position.set(mx - (n[0] - n[1] * 0.45) * 12, 9.2, mz - (n[1] + n[0] * 0.45) * 12); Object.assign(sonne.shadow.camera, { left: -r, right: r, top: r, bottom: -r, near: 2, far: 32 }); karte.x = mx; karte.z = mz;
  for (const d of def.gegenstaende) try { await anlegen(d); } catch (e) { console.error('Gegenstand übersprungen', d.id, e); }
  for (const t of teile.values()) if (t.klein) t.auf = unterlage(t, t.x, t.z)?.id ?? null;
  const s = def.start; ort.x = s.x; ort.z = s.z; if (s.blick) { const dx = s.blick[0] - s.x, dz = s.blick[2] - s.z; blick.w = Math.atan2(-dx, -dz); blick.n = Math.atan2(s.blick[1] - AUGE, Math.hypot(dx, dz)); }
  tageszeit(false); if (auftrag.anordnung) await herstellen(JSON.stringify(auftrag.anordnung));
  // Nach einem neuen Aufmaß kann es für eigene Möbel enger geworden sein.
  for (const t of teile.values()) if (t.extra && !t.weg && t.halt === 'boden' && !frei(t, t.x, t.z)) { const p = G.freierPlatz([t.x, t.z], (x, z) => frei(t, x, z)); if (p) versetzen(t, ...p); }
  groesse(); addEventListener('resize', groesse);
  $('laden').remove(); renderer.setAnimationLoop(takt); const neu = auftrag.moebel.find((m) => m.id && m.id === auftrag.einfuegen);
  if (def.raum.luecken.length && !neu && !(auftrag.anordnung?.raum && massstab.bestaetigt)) meldungZeigen(); else if (!massstab.bestaetigt) aufmassStart(); else if (neu) await hinzufuegen(ausFoto(neu)); else hinweis('Tippe ein Möbel an, dann kannst du es ziehen.');
}
start().catch((e) => { console.error(e); $('laden').textContent = 'Dieser Raum lässt sich nicht öffnen. Die Szenendatei fehlt oder ist beschädigt.'; });
window.__pruef = { raum: () => raum, karte, massstab: () => massstab, def: () => def, teile, frei, waehle, schalte, ort, blick, kamera, stand, zeichne: neuZeichnen, renderer, szene };
