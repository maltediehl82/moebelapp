// Baut die Raumhülle aus einem beliebigen Umriss: Boden, Decke, Wände, Fenster, Türen.
import * as THREE from 'three';
import * as M from './material.js';
import { waende } from './geometrie.js';

const rechteck = (x, y, b, h) => { const p = new THREE.Path(); p.moveTo(x, y); p.lineTo(x, y + h); p.lineTo(x + b, y + h); p.lineTo(x + b, y); p.closePath(); return p; };

export function baueRaum(raum, adresse = (x) => x) {
  const g = new THREE.Group(), W = waende(raum.umriss), H = raum.hoehe, wandMat = M.putz(raum.wandfarbe || '#eceae4'), weiss = M.lack('#f4f3ef', 0.4), wandNetze = [], tueren3d = [];
  wandMat.shadowSide = THREE.DoubleSide;
  let bodenMat = M.dielen(raum.bodenfarbe);
  if (raum.bodenbild) { const b = raum.bodenbild, t = new THREE.TextureLoader().load(adresse(b.datei), raum.fertig); t.colorSpace = THREE.SRGBColorSpace; t.wrapS = t.wrapT = THREE.MirroredRepeatWrapping; t.anisotropy = 8; t.repeat.set(1 / b.breite, 1 / b.tiefe); bodenMat = new THREE.MeshStandardMaterial({ map: t, roughness: 0.45 }); }
  const grund = new THREE.Shape(raum.umriss.map(([x, z]) => new THREE.Vector2(x, -z)));
  if (raum.bodenbild?.ganz) { const b = raum.bodenbild, t = bodenMat.map; t.wrapS = t.wrapT = THREE.ClampToEdgeWrapping; t.repeat.set(1 / b.breite, 1 / b.tiefe); t.offset.set(-b.x / b.breite, 1 + b.z / b.tiefe); }
  const boden = new THREE.Mesh(new THREE.ShapeGeometry(grund).rotateX(-Math.PI / 2), bodenMat); boden.receiveShadow = true; boden.name = 'boden'; g.add(boden);
  // Decke nur von unten sichtbar, damit der Blick von oben frei bleibt.
  const deckenMat = M.putz('#f3f2ee'); deckenMat.side = THREE.BackSide; deckenMat.shadowSide = THREE.DoubleSide;
  const decke = new THREE.Mesh(new THREE.ShapeGeometry(grund).rotateX(-Math.PI / 2), deckenMat); decke.position.y = H; decke.castShadow = decke.receiveShadow = true; g.add(decke);

  W.forEach((w, i) => {
    // Eigenes Koordinatensystem je Wand: x entlang der Wand, y nach oben, z in den Raum.
    const richtig = -w.u[1] * w.n[0] + w.u[0] * w.n[1] > 0, o = richtig ? w.a : w.b, k = new THREE.Group();
    k.position.set(o[0], 0, o[1]); k.rotation.y = w.winkel; g.add(k);
    const loecher = (raum.oeffnungen || []).filter((f) => f.wand === i).map((f) => ({ ...f, x: richtig ? f.von : w.laenge - f.von - f.breite }));
    // Kleiner Überstand, damit an den Kanten kein Himmel durchblitzt
    const form = new THREE.Shape([[-0.004, 0], [w.laenge + 0.004, 0], [w.laenge + 0.004, H + 0.02], [-0.004, H + 0.02]].map((p) => new THREE.Vector2(...p)));
    for (const f of loecher) form.holes.push(rechteck(f.x, Math.max(f.unten, 0.001), f.breite, f.hoehe));
    // Wand aus Fotos: Bild über die ganze Wandfläche
    let mat = wandMat; const wb = (raum.wandbilder || []).find((x) => x.wand === i);
    if (wb) { const t = new THREE.TextureLoader().load(adresse(wb.datei), raum.fertig); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 8; const a = wb.anker, q = a ? ((o[0] - a.p[0]) * Math.cos(w.winkel) - (o[1] - a.p[1]) * Math.sin(w.winkel)) / a.laenge : 0; t.repeat.set(1 / (a?.laenge ?? w.laenge), 1 / (a?.hoehe ?? H)); t.offset.x = q; mat = new THREE.MeshStandardMaterial({ map: t, roughness: 0.95 }); mat.shadowSide = THREE.DoubleSide; }
    const wand = new THREE.Mesh(new THREE.ShapeGeometry(form), mat); wand.castShadow = wand.receiveShadow = true; wand.userData.wand = i; k.add(wand); wandNetze.push(wand);
    const kasten = (mat, b, h, t, x, y, z) => { const m = new THREE.Mesh(new THREE.BoxGeometry(b, h, t), mat); m.position.set(x, y, z); m.castShadow = m.receiveShadow = true; k.add(m); return m; };

    // Stücke, die auf keiner Aufnahme zu sehen waren, sind gelb gestreift, bis sie jemand bestätigt oder zurechtzieht.
    for (const l of raum.luecken || []) if (l.wand === i) { const b = l.bis - l.von, m = new THREE.Mesh(new THREE.PlaneGeometry(b, H), streifen(b, H)); m.position.set((richtig ? l.von : w.laenge - l.bis) + b / 2, H / 2, 0.012); m.userData.luecke = i; m.raycast = () => {}; k.add(m); }

    // Fußleisten, an Türen unterbrochen
    let x = 0; const tueren = loecher.filter((f) => f.unten < 0.07).sort((a, b) => a.x - b.x);
    for (const f of [...tueren, { x: w.laenge, breite: 0 }]) { const l = f.x - x; if (l > 0.02) kasten(weiss, l, 0.07, 0.014, x + l / 2, 0.035, 0.007); x = f.x + f.breite; }

    for (const f of loecher) {
      const mx = f.x + f.breite / 2, my = f.unten + f.hoehe / 2, d = 0.2;
      const rahmen = f.art === 'tuer' && f.rahmenfarbe ? M.lack(f.rahmenfarbe, 0.5) : weiss; for (const s of [-1, 1]) kasten(rahmen, 0.02, f.hoehe, d, mx + s * (f.breite / 2 + 0.01), my, -d / 2 - 0.001);
      for (const s of [-1, 1]) kasten(weiss, f.breite + 0.04, 0.02, d, mx, my + s * (f.hoehe / 2 + 0.01), -d / 2 - 0.001);
      if (f.art === 'tuer') {
        // Türblatt an einem Scharnier, dahinter ein Stück Flur, damit man nicht ins Freie schaut.
        const seite = f.scharnier === 'links' ? -1 : 1, angel = new THREE.Group(), nr = tueren3d.length; angel.position.set(mx + (seite * f.breite) / 2, f.unten, -0.02); k.add(angel);
        const blatt = (mat, b, h, t, x, y, z) => { const m = new THREE.Mesh(new THREE.BoxGeometry(b, h, t), mat); m.position.set(x - (seite * f.breite) / 2, y, z); m.castShadow = m.receiveShadow = true; m.userData.tuer = nr; angel.add(m); };
        blatt(weiss, f.breite - 0.006, f.hoehe - 0.006, 0.04, 0, f.hoehe / 2, -0.02);
        if (!f.glatt) for (const [y, h] of [[0.27, 0.26], [0.67, 0.4]]) blatt(M.lack('#e9e7e1', 0.45), f.breite * 0.68, f.hoehe * h, 0.008, 0, f.hoehe * y, 0.002);
        const griff = M.metall('#a9acae', 0.3), gx = -seite * (f.breite / 2 - 0.06), gy = Math.min(1.02, f.hoehe * 0.5);
        for (const z of [0.035, -0.075]) { blatt(griff, 0.12, 0.018, 0.018, gx + seite * 0.05, gy, z); blatt(griff, 0.018, 0.018, 0.05, gx, gy, z > 0 ? 0.015 : -0.055); }
        const stelle = (offen) => { angel.rotation.y = seite * (offen ? (f.winkel || 85) : 0) * Math.PI / 180; }; stelle(!!f.offen); tueren3d.push({ gruppe: angel, offen: !!f.offen, stelle });
        const flur = new THREE.Mesh(new THREE.BoxGeometry(Math.max(1.6, f.breite * 2), H, 1.6), new THREE.MeshStandardMaterial({ color: '#e9e5dd', side: THREE.BackSide, roughness: 0.95, emissive: '#e9e5dd', emissiveIntensity: 0.12 })); flur.position.set(mx, H / 2, -1.01); k.add(flur);
        const flurboden = new THREE.Mesh(new THREE.PlaneGeometry(Math.max(1.6, f.breite * 2), 1.8).rotateX(-Math.PI / 2), M.dielen(raum.bodenfarbe)); flurboden.position.set(mx, 0.002, -0.91); k.add(flurboden);
        for (const s of [-1, 1]) kasten(rahmen, 0.07, f.hoehe + 0.07, 0.016, mx + s * (f.breite / 2 + 0.035), f.unten + (f.hoehe + 0.07) / 2, 0.008);
        kasten(rahmen, f.breite, 0.07, 0.016, mx, f.unten + f.hoehe + 0.035, 0.008);
      } else {
        const z = -0.13, r = 0.055;
        for (const s of [-1, 1]) { kasten(weiss, r, f.hoehe, 0.06, mx + s * (f.breite - r) / 2, my, z); kasten(weiss, f.breite, r, 0.06, mx, my + s * (f.hoehe - r) / 2, z); }
        if (f.breite > 1) kasten(weiss, r * 1.4, f.hoehe, 0.06, mx, my, z);
        const glas = kasten(new THREE.MeshPhysicalMaterial({ color: '#dfeaf0', transparent: true, opacity: 0.12, roughness: 0.03, depthWrite: false }), f.breite, f.hoehe, 0.006, mx, my, z); glas.castShadow = false;
        if (f.unten > 0.3) kasten(weiss, f.breite + 0.12, 0.03, 0.2, mx, f.unten - 0.015, 0.05);
      }
    }
  });
  return { gruppe: g, waende: W, wandNetze, boden, tueren: tueren3d };
}

let streifenBild = null;
function streifen(b, h) {
  streifenBild ??= M.leinwand(128, 128, (x) => { x.fillStyle = 'rgba(23,32,43,.55)'; x.fillRect(0, 0, 128, 128); x.fillStyle = '#f5c518'; for (const d of [-128, 0, 128]) { x.beginPath(); x.moveTo(d, 128); x.lineTo(d + 128, 0); x.lineTo(d + 192, 0); x.lineTo(d + 64, 128); x.fill(); } });
  const t = new THREE.CanvasTexture(streifenBild); t.colorSpace = THREE.SRGBColorSpace; t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(b / 0.5, h / 0.5);
  return new THREE.MeshBasicMaterial({ map: t, transparent: true, opacity: 0.8, toneMapped: false });
}

/** Linkes Ende (vom Raum aus gesehen) und Größe der Wand, auf die ein Foto gehört. Damit bleibt es an seinem Platz, wenn sich die Wand ändert. */
export function ankern(raum) {
  const W = waende(raum.umriss); for (const b of raum.wandbilder || []) if (!b.anker) { const w = W[b.wand], richtig = -w.u[1] * w.n[0] + w.u[0] * w.n[1] > 0; b.anker = { p: [...(richtig ? w.a : w.b)], laenge: w.laenge, hoehe: raum.hoehe }; }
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
