// Eingebaute Möbel. Jede Funktion baut ein Möbel in den Maßen [Breite, Höhe, Tiefe];
// Ursprung ist die Bodenmitte, die Vorderseite zeigt nach +z.
import * as THREE from 'three';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';
import * as M from './material.js';

function teil(g, geo, mat, x, y, z) {
  const m = new THREE.Mesh(geo, mat); m.position.set(x, y, z); m.castShadow = m.receiveShadow = true; g.add(m); return m;
}
const quader = (g, mat, b, h, t, x, y, z, r = 0.006) =>
  teil(g, new RoundedBoxGeometry(b, h, t, 3, Math.min(r, b / 2.01, h / 2.01, t / 2.01)), mat, x, y + h / 2, z);
const rohr = (g, mat, r0, r1, h, x, y, z, n = 24) => teil(g, new THREE.CylinderGeometry(r1, r0, h, n), mat, x, y + h / 2, z);
function beine(g, mat, b, h, t, r, rand = 0.06) {
  for (const x of [-1, 1]) for (const z of [-1, 1]) rohr(g, mat, r * 0.7, r, h, x * (b / 2 - rand), 0, z * (t / 2 - rand), 16);
}
/** Kissen: gewölbter Quader, wirkt weicher als eine harte Kiste. */
function kissen(g, mat, b, h, t, x, y, z, bauch = 0.025) {
  const geo = new RoundedBoxGeometry(b, h, t, 8, Math.min(h, t, b) * 0.32), p = geo.attributes.position;
  for (let i = 0; i < p.count; i++) {
    const u = 1 - (2 * p.getX(i) / b) ** 2, v = 1 - (2 * p.getZ(i) / t) ** 2, w = 1 - (2 * p.getY(i) / h) ** 2;
    p.setY(i, p.getY(i) + Math.sign(p.getY(i)) * bauch * Math.max(0, u * v));
    p.setZ(i, p.getZ(i) + Math.sign(p.getZ(i)) * bauch * Math.max(0, u * w) * 0.6);
  }
  geo.computeVertexNormals();
  return teil(g, geo, mat, x, y + h / 2, z);
}

function polster([b, h, t], { farbe = '#5d6d73', holz = '#8a5d35' }, plaetze) {
  const g = new THREE.Group(), s = M.stoff(farbe), a = Math.min(0.2, b * 0.14), sitz = 0.43, fuss = 0.12;
  beine(g, M.holz(holz), b, fuss, t, 0.025, 0.09);
  quader(g, s, b - 0.02, 0.17, t - 0.04, 0, fuss, 0, 0.03);
  for (const x of [-1, 1]) quader(g, s, a, 0.62 - fuss, t, x * (b - a) / 2, fuss, 0, 0.06);
  quader(g, s, b - 2 * a + 0.02, h - fuss - 0.06, 0.2, 0, fuss, -t / 2 + 0.1, 0.07);
  const n = plaetze, innen = (b - 2 * a) / n;
  for (let i = 0; i < n; i++) {
    const x = -b / 2 + a + innen * (i + 0.5);
    kissen(g, s, innen - 0.008, sitz - fuss - 0.15, t - 0.2, x, fuss + 0.16, 0.1);
    const r = kissen(g, s, innen - 0.012, h - sitz + 0.0, 0.17, x, sitz - 0.02, -t / 2 + 0.27, 0.03); r.rotation.x = -0.16;
  }
  return g;
}

function leuchtstoff(farbe) {
  return new THREE.MeshStandardMaterial({ color: farbe, roughness: 0.9, side: THREE.DoubleSide, emissive: '#ffc98a', emissiveIntensity: 0 });
}
function lampe(g, schirm, y, staerke, weite) {
  const licht = new THREE.PointLight('#ffcf9a', 0, weite, 1.8); licht.position.y = y; g.add(licht);
  g.userData.schalten = (an) => { licht.intensity = an ? staerke : 0; schirm.emissiveIntensity = an ? 0.9 : 0; };
  return g;
}

const bildLaden = (u) => new THREE.TextureLoader().loadAsync(u).then((x) => { x.colorSpace = THREE.SRGBColorSpace; x.anisotropy = 8; return x; });

export const BAUARTEN = {
  sofa: (m, o) => polster(m, o, Math.max(2, Math.round((m[0] - 0.4) / 0.75))),
  sessel: (m, o) => polster(m, o, 1),

  tisch([b, h, t], { farbe = '#b98550' }) {
    const g = new THREE.Group(), w = M.holz(farbe);
    quader(g, w, b, 0.035, t, 0, h - 0.035, 0, 0.012); beine(g, w, b, h - 0.035, t, 0.032, 0.09);
    for (const z of [-1, 1]) quader(g, w, b - 0.2, 0.07, 0.022, 0, h - 0.105, z * (t / 2 - 0.09));
    for (const x of [-1, 1]) quader(g, w, 0.022, 0.07, t - 0.2, x * (b / 2 - 0.09), h - 0.105, 0);
    return g;
  },

  stuhl([b, h, t], { farbe = '#a8733f', bezug = '#d9d4c7' }) {
    const g = new THREE.Group(), w = M.holz(farbe), sitz = 0.45;
    for (const x of [-1, 1]) {
      rohr(g, w, 0.012, 0.018, sitz, x * (b / 2 - 0.035), 0, t / 2 - 0.035, 14);
      const r = rohr(g, w, 0.013, 0.017, h, x * (b / 2 - 0.035), 0, -t / 2 + 0.05, 14); r.rotation.x = -0.05;
    }
    kissen(g, M.stoff(bezug, 4), b, 0.06, t - 0.02, 0, sitz - 0.05, 0.01, 0.01);
    for (const y of [0.72, 0.93]) quader(g, w, b - 0.05, 0.065, 0.02, 0, h * y - 0.02, -t / 2 + 0.03, 0.009);
    return g;
  },

  regal([b, h, t], { farbe = '#c8a071', buecher = true, saat = 3 }) {
    const g = new THREE.Group(), w = M.holz(farbe), r = M.zufall(saat * 977), faecher = Math.max(2, Math.round(h / 0.37)), d = 0.022;
    for (const x of [-1, 1]) quader(g, w, d, h, t, x * (b - d) / 2, 0, 0, 0.003);
    quader(g, w, b - 2 * d, h, 0.008, 0, 0, -t / 2 + 0.004, 0.002);
    const fh = (h - d) / faecher, toene = ['#7b2d26', '#d8c9a8', '#26424f', '#3f5a40', '#c0892f', '#e7e3da', '#4b3a52', '#8c4a2f', '#1f2a33'].map((f) => M.lack(f, 0.75));
    for (let i = 0; i <= faecher; i++) quader(g, w, b - 2 * d, d, t - 0.01, 0, i * fh, 0, 0.003);
    if (buecher) for (let i = 0; i < faecher; i++) {
      let x = -b / 2 + d + 0.01; const ende = b / 2 - d - 0.02 - r() * b * 0.35;
      while (x < ende) {
        const bb = 0.016 + r() * 0.03, bh = Math.min(fh - d - 0.03, 0.19 + r() * 0.11), bt = Math.min(t - 0.05, 0.14 + r() * 0.06);
        quader(g, toene[(r() * toene.length) | 0], bb, bh, bt, x + bb / 2, i * fh + d, t / 2 - 0.02 - bt / 2 - r() * 0.02, 0.002); x += bb + 0.001;
      }
    }
    return g;
  },

  schrank([b, h, t], { farbe = '#e6e3dc', front = null, griff = '#2b2d2f', tueren }) {
    const g = new THREE.Group(), korpus = farbe === 'holz' ? M.holz() : M.lack(farbe, 0.45), n = tueren || Math.max(1, Math.round(b / 0.55));
    quader(g, M.lack('#3a3733'), b - 0.04, 0.07, t - 0.05, 0, 0, -0.01); quader(g, korpus, b, h - 0.07, t - 0.022, 0, 0.07, -0.011, 0.004);
    const f = front ? M.holz(front) : korpus, tb = b / n;
    for (let i = 0; i < n; i++) {
      const x = -b / 2 + tb * (i + 0.5);
      quader(g, f, tb - 0.004, h - 0.08, 0.02, x, 0.075, t / 2 - 0.011, 0.003);
      quader(g, M.metall(griff), 0.012, Math.min(0.3, h * 0.35), 0.016, x + (i % 2 ? -1 : 1) * (tb / 2 - 0.045), h > 1.2 ? 0.95 : h * 0.4, t / 2 + 0.006, 0.004);
    }
    return g;
  },

  fernseher([b, h, t]) {
    const g = new THREE.Group(), s = M.lack('#0b0c0d', 0.4), fuss = 0.06, bh = h - fuss;
    quader(g, s, b, bh, 0.035, 0, fuss, 0, 0.006); quader(g, s, b * 0.35, 0.012, t, 0, 0, 0); quader(g, s, 0.12, fuss + 0.03, 0.02, 0, 0, -0.01);
    const c = M.leinwand(512, 288, () => {}), x = c.getContext('2d'), tex = M.textur(c);
    const aus = new THREE.MeshPhysicalMaterial({ color: '#050607', roughness: 0.12, clearcoat: 1 }), an = new THREE.MeshBasicMaterial({ map: tex, toneMapped: false });
    const bild = teil(g, new THREE.PlaneGeometry(b - 0.016, bh - 0.016), aus, 0, fuss + bh / 2, 0.0185); bild.castShadow = false;
    const licht = new THREE.PointLight('#9cc4ff', 0, 5, 1.6); licht.position.set(0, h / 2, 0.5); g.add(licht);
    g.userData.schalten = (j) => { bild.material = j ? an : aus; licht.intensity = j ? 2.2 : 0; };
    // Abspann-taugliches Testbild: ziehende Hügel unter wechselndem Himmel.
    g.userData.takt = (z) => {
      const v = x.createLinearGradient(0, 0, 0, 288), w = (z * 9) % 360;
      v.addColorStop(0, `hsl(${205 + Math.sin(z / 9) * 25} 60% 38%)`); v.addColorStop(0.7, `hsl(${25 + Math.sin(z / 9) * 15} 75% 68%)`); x.fillStyle = v; x.fillRect(0, 0, 512, 288);
      x.fillStyle = '#fff3cf'; x.beginPath(); x.arc(360 + Math.sin(w / 57) * 40, 110, 24, 0, 7); x.fill();
      [['#54708a', 22, 165, 26], ['#38546a', 45, 200, 22], ['#1e3444', 85, 238, 18]].forEach(([f, tempo, hoehe, hub], k) => {
        x.fillStyle = f; x.beginPath(); x.moveTo(0, 288);
        for (let i = 0; i <= 512; i += 8) { const q = (i + z * tempo) / (90 - k * 14); x.lineTo(i, hoehe + Math.sin(q) * hub + Math.sin(q * 2.3 + k) * hub * 0.4); }
        x.lineTo(512, 288); x.fill();
      });
      tex.needsUpdate = true;
    };
    return g;
  },

  stehlampe([b, h], { farbe = '#efe3cc' }) {
    const g = new THREE.Group(), m = M.metall('#2b2d2f'), s = leuchtstoff(farbe), sh = Math.min(0.32, h * 0.3);
    rohr(g, m, b * 0.36, b * 0.35, 0.02, 0, 0, 0, 40); rohr(g, m, 0.01, 0.01, h - 0.05, 0, 0.02, 0, 12);
    teil(g, new THREE.CylinderGeometry(b * 0.36, b / 2, sh, 48, 1, true), s, 0, h - sh / 2, 0).castShadow = false;
    return lampe(g, s, h - sh / 2, 7, 8);
  },

  haengelampe([b, h], { farbe = '#e9e4d8' }) {
    const g = new THREE.Group(), m = M.metall('#2b2d2f'), s = leuchtstoff(farbe), sh = Math.min(0.26, h * 0.45);
    rohr(g, m, 0.05, 0.05, 0.025, 0, h - 0.025, 0); rohr(g, m, 0.004, 0.004, h - sh, 0, sh, 0, 8);
    teil(g, new THREE.SphereGeometry(b / 2, 48, 24, 0, Math.PI * 2, 0, Math.PI / 2).scale(1, (2 * sh) / b, 1), s, 0, 0, 0).castShadow = false;
    return lampe(g, s, 0.02, 11, 9);
  },

  teppich([b, h, t], { farbe = '#b9b0a0', streifen = '#7f7a70', bild }) {
    const g = new THREE.Group(), c = M.leinwand(512, Math.round((512 * t) / b), (x, w, k) => {
      const r = M.zufall(17); x.fillStyle = farbe; x.fillRect(0, 0, w, k); x.strokeStyle = streifen; x.lineWidth = 7; x.strokeRect(22, 22, w - 44, k - 44); x.lineWidth = 2; x.strokeRect(36, 36, w - 72, k - 72);
      for (let i = 0; i < 26000; i++) { x.fillStyle = `rgba(${r() > 0.5 ? '255,255,255' : '40,32,22'},.09)`; x.fillRect(r() * w, r() * k, 2, 2); }
    });
    const mat = M.stoff('#ffffff', 22); mat.map = M.textur(c); if (bild) g.userData.laden = bildLaden(bild).then((x) => { mat.map = x; mat.needsUpdate = true; });
    const p = teil(g, new THREE.PlaneGeometry(b, t).rotateX(-Math.PI / 2), mat, 0, h, 0); p.castShadow = false;
    quader(g, M.stoff(farbe), b, h * 0.9, t, 0, 0, 0, 0.004).castShadow = false;
    return g;
  },

  pflanze([b, h], { topf = '#d5cfc3', saat = 1 }) {
    const g = new THREE.Group(), r = M.zufall(saat * 7919), th = Math.min(0.34, h * 0.28), tr = Math.min(b * 0.3, 0.17);
    rohr(g, M.lack(topf, 0.7), tr * 0.78, tr, th, 0, 0, 0, 36); rohr(g, M.lack('#2e2119', 1), tr * 0.93, tr * 0.93, 0.004, 0, th - 0.002, 0);
    const form = new THREE.Shape(); form.moveTo(0, 0); form.bezierCurveTo(0.42, 0.18, 0.46, 0.7, 0, 1); form.bezierCurveTo(-0.46, 0.7, -0.42, 0.18, 0, 0);
    const blatt = new THREE.ShapeGeometry(form, 8), p = blatt.attributes.position;
    for (let i = 0; i < p.count; i++) p.setZ(i, Math.abs(p.getX(i)) * 0.35 - p.getY(i) ** 2 * 0.35);
    blatt.computeVertexNormals();
    const gruen = ['#2f5b34', '#3c6e3d', '#4d7f45'].map((f) => new THREE.MeshStandardMaterial({ color: f, roughness: 0.5, side: THREE.DoubleSide })), stiel = M.lack('#5f7a45', 0.8);
    const n = 24, oben = h - th;
    for (let i = 0; i < n; i++) {
      const q = i / n, w = i * 2.4, gr = Math.min(b * 0.5, 0.34) * (1 - q * 0.35), hh = th + oben * (0.25 + q * 0.62), weit = Math.max(0.02, b / 2 - gr * 0.75) * (0.55 + r() * 0.45) * (1 - q * 0.55);
      const e = new THREE.Vector3(Math.cos(w) * weit, hh, Math.sin(w) * weit), k = new THREE.QuadraticBezierCurve3(new THREE.Vector3(0, th, 0), new THREE.Vector3(0, hh * 0.85, 0), e);
      teil(g, new THREE.TubeGeometry(k, 8, 0.004, 5), stiel, 0, 0, 0);
      const l = teil(g, blatt, gruen[i % 3], e.x, e.y, e.z); l.scale.set(gr * 0.75, gr, gr); l.rotation.set(0.75 - q * 0.5, Math.PI / 2 - w, 0, 'YXZ');
    }
    return g;
  },

  bild([b, h, t], { motiv = 0 }) {
    const g = new THREE.Group(), c = M.leinwand(384, Math.round((384 * h) / b), (x, w, k) => {
      const F = [['#e9e2d3', '#1f4fd8', '#f5c518', '#20262e'], ['#dfe5e4', '#2f5b4c', '#d98b5f', '#1d2b2a'], ['#efe9e0', '#7b2d26', '#c9a26a', '#2a3a4a']][motiv % 3], r = M.zufall(motiv * 31 + 5);
      x.fillStyle = F[0]; x.fillRect(0, 0, w, k);
      for (let i = 0; i < 5; i++) { x.fillStyle = F[1 + (i % 3)]; x.globalAlpha = 0.9; x.beginPath(); const px = w * (0.25 + r() * 0.5), py = k * (0.25 + r() * 0.5), q = w * (0.1 + r() * 0.2); i % 2 ? x.arc(px, py, q, 0, 7) : x.arc(px, py, q * 1.3, Math.PI, 0); x.fill(); }
    });
    quader(g, M.holz('#6b4a2c'), b, h, t, 0, 0, 0, 0.004);
    const m = new THREE.MeshStandardMaterial({ map: M.textur(c), roughness: 0.6 }); teil(g, new THREE.PlaneGeometry(b - 0.05, h - 0.05), m, 0, h / 2, t / 2 + 0.001).castShadow = false;
    return g;
  },

  vase([b, h], { farbe = '#2c5e6e' }) {
    const g = new THREE.Group(), P = [[0, 0], [0.55, 0], [0.8, 0.15], [1, 0.42], [0.75, 0.7], [0.4, 0.85], [0.5, 1], [0.42, 1], [0.32, 0.85]].map(([x, y]) => new THREE.Vector2((x * b) / 2, y * h));
    teil(g, new THREE.LatheGeometry(new THREE.SplineCurve(P).getPoints(40), 48), new THREE.MeshPhysicalMaterial({ color: farbe, roughness: 0.25, clearcoat: 0.7, side: THREE.DoubleSide }), 0, 0, 0); return g;
  },

  hocker([b, h, t], { farbe = '#6b4a35' }) { const g = new THREE.Group(), w = M.holz('#8a5d35'); kissen(g, M.stoff(farbe, 4), b, 0.09, t, 0, h - 0.09, 0, 0.01); beine(g, w, b, h - 0.08, t, 0.022, 0.05); return g; },

  heizung([b, h, t], { farbe = '#eeece6' }) {
    const g = new THREE.Group(), m = M.lack(farbe, 0.4); quader(g, m, b, h, t * 0.7, 0, 0, 0, 0.006);
    for (let x = -b / 2 + 0.035; x < b / 2 - 0.02; x += 0.05) quader(g, m, 0.022, h - 0.06, 0.012, x, 0.03, t * 0.35 + 0.004, 0.005); return g;
  },

  /** Bett; `oben` ist die Draufsicht aus den Fotos, Fußende zeigt nach vorn. */
  bett([b, h, t], { farbe = '#b9b2a6', oben }) {
    const g = new THREE.Group(), hoch = Math.min(0.5, h), w = M.stoff(farbe); quader(g, M.holz('#a98a63'), b, 0.2, t, 0, 0.04, 0, 0.02); if (h > 0.62) quader(g, M.lack('#ebe6dd', 0.6), b, h, 0.05, 0, 0, -t / 2 + 0.025, 0.01);
    const geo = new RoundedBoxGeometry(b, hoch - 0.2, t - 0.06, 10, 0.06), p = geo.attributes.position, uv = geo.attributes.uv; for (let i = 0; i < p.count; i++) uv.setXY(i, p.getX(i) / b + 0.5, 0.5 - p.getZ(i) / t);
    const m = teil(g, geo, w, 0, 0.2 + (hoch - 0.2) / 2, 0.03); if (oben) g.userData.laden = bildLaden(oben).then((x) => { m.material = new THREE.MeshStandardMaterial({ map: x, roughness: 0.95 }); }); return g;
  },

  /** Kantiges Möbel mit dem entzerrten Foto auf der Vorderseite. */
  kiste([b, h, t], { farbe = '#a08a70', vorn }) {
    const g = new THREE.Group(); quader(g, M.lack(farbe, 0.6), b, h, t - 0.002, 0, 0, -0.001, 0.004);
    if (vorn) { const f = teil(g, new THREE.PlaneGeometry(b, h), new THREE.MeshStandardMaterial({ roughness: 0.55 }), 0, h / 2, t / 2 + 0.001); f.castShadow = false; g.userData.laden = bildLaden(vorn).then((x) => { f.material.map = x; f.material.needsUpdate = true; }); } return g;
  },

  /** Möbel aus einem Foto: echter Körper in Originalgröße, Foto auf der Vorderseite. */
  foto([b, h, t], { bild, farbe = '#b7b2a8' }) {
    const g = new THREE.Group(), mat = M.lack(farbe, 0.6);
    quader(g, mat, b, h, t, 0, 0, 0, 0.003);
    const f = new THREE.MeshStandardMaterial({ color: '#ffffff', roughness: 0.6 });
    teil(g, new THREE.PlaneGeometry(b, h), f, 0, h / 2, t / 2 + 0.002).castShadow = false;
    g.userData.laden = new THREE.TextureLoader().loadAsync(bild).then((x) => { x.colorSpace = THREE.SRGBColorSpace; x.anisotropy = 8; f.map = x; f.needsUpdate = true; });
    return g;
  },
};
