// Oberflächen aus dem Rechner: Holz, Stoff, Putz. Keine fremden Bilddateien nötig.
import * as THREE from 'three';

function zufall(saat) { let s = saat; return () => ((s = (s * 16807) % 2147483647) / 2147483647); }

function leinwand(b, h, malen) {
  const c = document.createElement('canvas'); c.width = b; c.height = h; malen(c.getContext('2d'), b, h); return c;
}

function textur(c, farbe = true) {
  const t = new THREE.CanvasTexture(c);
  t.wrapS = t.wrapT = THREE.RepeatWrapping; t.anisotropy = 8;
  if (farbe) t.colorSpace = THREE.SRGBColorSpace;
  return t;
}

const speicher = new Map();
const einmal = (k, f) => { if (!speicher.has(k)) speicher.set(k, f()); return speicher.get(k); };

function maserung(g, x, y, b, h, r, ton) {
  g.save(); g.beginPath(); g.rect(x, y, b, h); g.clip();
  g.fillStyle = `hsl(33 ${20 + r() * 8}% ${ton + r() * 7}%)`; g.fillRect(x, y, b, h);
  const mitte = r() * h, faktor = 0.4 + r();
  for (let i = 0; i < h / 1.6; i++) {
    const y0 = y + r() * h, a = (y0 - y - mitte) / h;
    g.strokeStyle = `rgba(72,42,16,${0.03 + r() * 0.13})`; g.lineWidth = 0.4 + r() * 1.3;
    g.beginPath(); g.moveTo(x, y0);
    for (let k = 1; k <= 12; k++) g.lineTo(x + (b * k) / 12, y0 + Math.sin(k * 0.55 * faktor + mitte) * a * 16 + (r() - 0.5) * 1.5);
    g.stroke();
  }
  g.restore();
}

const holzBild = () => einmal('holz', () => textur(leinwand(1024, 512, (g, b, h) => maserung(g, 0, 0, b, h, zufall(7), 78))));

const dielenBild = () => einmal('dielen', () => textur(leinwand(2048, 1024, (g, b, h) => {
  const r = zufall(23), reihen = 8, hoehe = h / reihen;
  for (let i = 0; i < reihen; i++) {
    let x = -r() * 700;
    while (x < b) {
      const l = 620 + r() * 500;
      maserung(g, x, i * hoehe, l, hoehe, r, 62 + r() * 11);
      g.fillStyle = 'rgba(40,22,8,.55)'; g.fillRect(x, i * hoehe, 2, hoehe); x += l;
    }
    g.fillStyle = 'rgba(40,22,8,.5)'; g.fillRect(0, i * hoehe, b, 2);
  }
})));

const gewebe = () => einmal('gewebe', () => textur(leinwand(256, 256, (g, b, h) => {
  const r = zufall(5);
  for (let y = 0; y < h; y += 4) for (let x = 0; x < b; x += 4) {
    const v = ((x + y) / 4) % 2 ? 150 : 105; const w = v + r() * 60;
    g.fillStyle = `rgb(${w},${w},${w})`; g.fillRect(x, y, 4, 4);
  }
}), false));

const koernung = () => einmal('putz', () => textur(leinwand(512, 512, (g, b, h) => {
  const r = zufall(11), d = g.createImageData(b, h);
  for (let i = 0; i < d.data.length; i += 4) { const v = 118 + r() * 60; d.data[i] = d.data[i + 1] = d.data[i + 2] = v; d.data[i + 3] = 255; }
  g.putImageData(d, 0, 0); g.globalAlpha = 0.5; g.filter = 'blur(2px)'; g.drawImage(g.canvas, 0, 0);
}), false));

const mitWiederholung = (t, x, y = x) => einmal(`${t.uuid}/${x}/${y}`, () => { const k = t.clone(); k.repeat.set(x, y); k.needsUpdate = true; return k; });

export const holz = (farbe = '#c99a62', rauh = 0.5) => new THREE.MeshStandardMaterial({ map: holzBild(), color: farbe, roughness: rauh, bumpMap: holzBild(), bumpScale: 0.25 });
export const stoff = (farbe, dicht = 7) => new THREE.MeshPhysicalMaterial({ color: farbe, roughness: 0.95, bumpMap: mitWiederholung(gewebe(), dicht), bumpScale: 1.2, sheen: 0.35, sheenRoughness: 0.6, sheenColor: new THREE.Color(farbe).lerp(new THREE.Color('#fff'), 0.5) });
export const lack = (farbe, rauh = 0.35) => new THREE.MeshStandardMaterial({ color: farbe, roughness: rauh });
export const metall = (farbe = '#2b2d2f', rauh = 0.35) => new THREE.MeshStandardMaterial({ color: farbe, roughness: rauh, metalness: 0.85 });
export const putz = (farbe) => new THREE.MeshStandardMaterial({ color: farbe, roughness: 0.95, bumpMap: mitWiederholung(koernung(), 1.2), bumpScale: 0.35 });
export const dielen = (farbe = '#d8b48a') => new THREE.MeshStandardMaterial({ map: mitWiederholung(dielenBild(), 0.42, 0.84), color: farbe, roughness: 0.42, bumpMap: mitWiederholung(dielenBild(), 0.42, 0.84), bumpScale: 0.5 });
export { leinwand, textur, zufall };
