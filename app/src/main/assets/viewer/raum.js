// Baut die Raumhülle aus einem beliebigen Umriss: Boden, Decke, Wände, Fenster, Türen.
import * as THREE from 'three';
import * as M from './material.js';
import { waende } from './geometrie.js';

const rechteck = (x, y, b, h) => { const p = new THREE.Path(); p.moveTo(x, y); p.lineTo(x, y + h); p.lineTo(x + b, y + h); p.lineTo(x + b, y); p.closePath(); return p; };

export function baueRaum(raum) {
  const g = new THREE.Group(), W = waende(raum.umriss), H = raum.hoehe, wandMat = M.putz(raum.wandfarbe || '#eceae4'), weiss = M.lack('#f4f3ef', 0.4), wandNetze = [];
  wandMat.shadowSide = THREE.DoubleSide;
  const grund = new THREE.Shape(raum.umriss.map(([x, z]) => new THREE.Vector2(x, -z)));
  const boden = new THREE.Mesh(new THREE.ShapeGeometry(grund).rotateX(-Math.PI / 2), M.dielen(raum.bodenfarbe)); boden.receiveShadow = true; boden.name = 'boden'; g.add(boden);
  // Decke nur von unten sichtbar, damit der Blick von oben frei bleibt.
  const deckenMat = M.putz('#f3f2ee'); deckenMat.side = THREE.BackSide; deckenMat.shadowSide = THREE.DoubleSide;
  const decke = new THREE.Mesh(new THREE.ShapeGeometry(grund).rotateX(-Math.PI / 2), deckenMat); decke.position.y = H; decke.castShadow = decke.receiveShadow = true; g.add(decke);

  W.forEach((w, i) => {
    // Eigenes Koordinatensystem je Wand: x entlang der Wand, y nach oben, z in den Raum.
    const richtig = -w.u[1] * w.n[0] + w.u[0] * w.n[1] > 0, o = richtig ? w.a : w.b, k = new THREE.Group();
    k.position.set(o[0], 0, o[1]); k.rotation.y = w.winkel; g.add(k);
    const loecher = (raum.oeffnungen || []).filter((f) => f.wand === i).map((f) => ({ ...f, x: richtig ? f.von : w.laenge - f.von - f.breite }));
    const form = new THREE.Shape([[0, 0], [w.laenge, 0], [w.laenge, H], [0, H]].map((p) => new THREE.Vector2(...p)));
    for (const f of loecher) form.holes.push(rechteck(f.x, Math.max(f.unten, 0.001), f.breite, f.hoehe));
    const wand = new THREE.Mesh(new THREE.ShapeGeometry(form), wandMat); wand.castShadow = wand.receiveShadow = true; wand.userData.wand = i; k.add(wand); wandNetze.push(wand);
    const kasten = (mat, b, h, t, x, y, z) => { const m = new THREE.Mesh(new THREE.BoxGeometry(b, h, t), mat); m.position.set(x, y, z); m.castShadow = m.receiveShadow = true; k.add(m); return m; };

    // Fußleisten, an Türen unterbrochen
    let x = 0; const tueren = loecher.filter((f) => f.unten < 0.07).sort((a, b) => a.x - b.x);
    for (const f of [...tueren, { x: w.laenge, breite: 0 }]) { const l = f.x - x; if (l > 0.02) kasten(weiss, l, 0.07, 0.014, x + l / 2, 0.035, 0.007); x = f.x + f.breite; }

    for (const f of loecher) {
      const mx = f.x + f.breite / 2, my = f.unten + f.hoehe / 2, d = 0.2;
      for (const s of [-1, 1]) kasten(weiss, 0.02, f.hoehe, d, mx + s * (f.breite / 2 + 0.01), my, -d / 2 - 0.001);
      for (const s of [-1, 1]) kasten(weiss, f.breite + 0.04, 0.02, d, mx, my + s * (f.hoehe / 2 + 0.01), -d / 2 - 0.001);
      if (f.art === 'tuer') {
        kasten(weiss, f.breite, f.hoehe, 0.04, mx, my, -0.06);
        for (const [y, h] of [[0.32, 0.26], [0.72, 0.4]]) kasten(M.lack('#e9e7e1', 0.45), f.breite * 0.68, f.hoehe * h, 0.012, mx, f.unten + f.hoehe * y - (y > 0.5 ? 0 : 0.1), -0.038);
        kasten(M.metall('#8f9294', 0.3), 0.12, 0.018, 0.018, f.x + 0.12, 1.02, 0.012); kasten(M.metall('#8f9294', 0.3), 0.018, 0.018, 0.05, f.x + 0.07, 1.02, -0.015);
        for (const s of [-1, 1]) kasten(weiss, 0.07, f.hoehe + 0.07, 0.016, mx + s * (f.breite / 2 + 0.035), f.unten + (f.hoehe + 0.07) / 2, 0.008);
        kasten(weiss, f.breite, 0.07, 0.016, mx, f.unten + f.hoehe + 0.035, 0.008);
      } else {
        const z = -0.13, r = 0.055;
        for (const s of [-1, 1]) { kasten(weiss, r, f.hoehe, 0.06, mx + s * (f.breite - r) / 2, my, z); kasten(weiss, f.breite, r, 0.06, mx, my + s * (f.hoehe - r) / 2, z); }
        if (f.breite > 1) kasten(weiss, r * 1.4, f.hoehe, 0.06, mx, my, z);
        const glas = kasten(new THREE.MeshPhysicalMaterial({ color: '#dfeaf0', transparent: true, opacity: 0.12, roughness: 0.03, depthWrite: false }), f.breite, f.hoehe, 0.006, mx, my, z); glas.castShadow = false;
        if (f.unten > 0.3) kasten(weiss, f.breite + 0.12, 0.03, 0.2, mx, f.unten - 0.015, 0.05);
      }
    }
  });
  return { gruppe: g, waende: W, wandNetze, boden };
}

/** Himmel mit dunstigem Horizont als große Kugel hinter den Fenstern. */
export function baueHimmel() {
  const c = M.leinwand(1024, 512, (x, b, h) => {
    const v = x.createLinearGradient(0, 0, 0, h);
    [[0, '#7fa9d6'], [0.42, '#cfe0ee'], [0.5, '#eef2f2'], [0.505, '#a9b8a0'], [0.6, '#7f9470'], [1, '#6b7f5c']].forEach(([s, f]) => v.addColorStop(s, f)); x.fillStyle = v; x.fillRect(0, 0, b, h);
    const r = M.zufall(41); for (let i = 0; i < 260; i++) { x.fillStyle = `hsla(${95 + r() * 30} ${18 + r() * 14}% ${36 + r() * 20}% / .75)`; x.beginPath(); x.ellipse(r() * b, h * 0.5 + 3 - r() * 7, 7 + r() * 20, 4 + r() * 11, 0, 0, 7); x.fill(); }
  });
  const m = new THREE.Mesh(new THREE.SphereGeometry(60, 48, 24), new THREE.MeshBasicMaterial({ map: M.textur(c), side: THREE.BackSide, fog: false })); m.position.y = 1.2; return m;
}
