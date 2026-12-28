// Reine Rechenfunktionen ohne three.js, damit sie sich mit `node --test` prüfen lassen.
// Maße in Metern, Grundriss in der x/z-Ebene, Winkel in Radiant (wie rotation.y in three.js).

export function flaeche(poly) {
  let s = 0;
  for (let i = 0; i < poly.length; i++) {
    const [ax, az] = poly[i], [bx, bz] = poly[(i + 1) % poly.length];
    s += ax * bz - bx * az;
  }
  return s / 2;
}

/** Eckpunkte eines gedrehten Rechtecks (Breite b in x, Tiefe t in z). */
export function ecken(x, z, b, t, w) {
  const c = Math.cos(w), s = Math.sin(w);
  return [[-b / 2, -t / 2], [b / 2, -t / 2], [b / 2, t / 2], [-b / 2, t / 2]]
    .map(([u, v]) => [x + u * c + v * s, z - u * s + v * c]);
}

export function punktInPolygon([x, z], poly) {
  let innen = false;
  for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
    const [ax, az] = poly[i], [bx, bz] = poly[j];
    if ((az > z) !== (bz > z) && x < ((bx - ax) * (z - az)) / (bz - az) + ax) innen = !innen;
  }
  return innen;
}

/** Trennachsentest für zwei konvexe Vielecke. Berührung zählt nicht als Überlappung. */
export function ueberlappt(A, B, spiel = 0.005) {
  for (const P of [A, B]) {
    for (let i = 0; i < P.length; i++) {
      const [ax, az] = P[i], [bx, bz] = P[(i + 1) % P.length];
      const l = Math.hypot(bx - ax, bz - az) || 1, nx = (bz - az) / l, nz = (ax - bx) / l;
      let a0 = Infinity, a1 = -Infinity, b0 = Infinity, b1 = -Infinity;
      for (const [x, z] of A) { const d = x * nx + z * nz; a0 = Math.min(a0, d); a1 = Math.max(a1, d); }
      for (const [x, z] of B) { const d = x * nx + z * nz; b0 = Math.min(b0, d); b1 = Math.max(b1, d); }
      if (a1 - spiel <= b0 || b1 - spiel <= a0) return false;
    }
  }
  return true;
}

function kreuzt([ax, az], [bx, bz], [cx, cz], [dx, dz]) {
  const k = (px, pz, qx, qz, rx, rz) => (qx - px) * (rz - pz) - (qz - pz) * (rx - px);
  return k(ax, az, bx, bz, cx, cz) * k(ax, az, bx, bz, dx, dz) < 0
    && k(cx, cz, dx, dz, ax, az) * k(cx, cz, dx, dz, bx, bz) < 0;
}

/** Liegt das Rechteck ganz im Raum? Funktioniert auch bei L-förmigen und schiefen Räumen. */
export function imRaum(E, poly, spiel = 0.005) {
  const mx = E.reduce((s, p) => s + p[0], 0) / E.length, mz = E.reduce((s, p) => s + p[1], 0) / E.length;
  // Ein wenig nach innen ziehen, damit Möbel bündig an der Wand stehen dürfen.
  const K = E.map(([x, z]) => {
    const l = Math.hypot(x - mx, z - mz) || 1;
    return [x - ((x - mx) / l) * spiel * 1.5, z - ((z - mz) / l) * spiel * 1.5];
  });
  if (!K.every((p) => punktInPolygon(p, poly))) return false;
  for (let i = 0; i < poly.length; i++) {
    const a = poly[i], b = poly[(i + 1) % poly.length];
    if (punktInPolygon(a, K)) return false;
    for (let j = 0; j < K.length; j++) if (kreuzt(a, b, K[j], K[(j + 1) % K.length])) return false;
  }
  return true;
}

/** Bewegt sich in kleinen Schritten zum Ziel und gleitet dabei an Hindernissen entlang. */
export function gleiten([x, z], [zx, zz], frei, schritt = 0.03) {
  const n = Math.max(1, Math.ceil(Math.hypot(zx - x, zz - z) / schritt));
  const dx = (zx - x) / n, dz = (zz - z) / n;
  for (let i = 0; i < n; i++) {
    if (frei(x + dx, z + dz)) { x += dx; z += dz; }
    else if (dx && frei(x + dx, z)) x += dx;
    else if (dz && frei(x, z + dz)) z += dz;
    else break;
  }
  return [x, z];
}

/** Sucht rund um eine Stelle den nächsten freien Platz. */
export function freierPlatz([x, z], frei, weite = 6, raster = 0.1) {
  if (frei(x, z)) return [x, z];
  for (let r = raster; r <= weite; r += raster) {
    const n = Math.max(8, Math.ceil((2 * Math.PI * r) / raster));
    for (let i = 0; i < n; i++) {
      const w = (i / n) * 2 * Math.PI, p = [x + Math.cos(w) * r, z + Math.sin(w) * r];
      if (frei(p[0], p[1])) return p;
    }
  }
  return null;
}

/** Wände als Strecken a→b mit nach innen zeigender Normale. Die Reihenfolge entspricht dem Umriss. */
export function waende(poly) {
  const v = flaeche(poly) > 0 ? 1 : -1;
  return poly.map((a, i) => {
    const b = poly[(i + 1) % poly.length], l = Math.hypot(b[0] - a[0], b[1] - a[1]);
    const u = [(b[0] - a[0]) / l, (b[1] - a[1]) / l], n = [-u[1] * v, u[0] * v];
    return { a, b, laenge: l, u, n, winkel: Math.atan2(n[0], n[1]) };
  });
}

// ---------- Wände nachbessern ----------
const abstand = (a, b) => Math.hypot(a[0] - b[0], a[1] - b[1]);
/** Schnittpunkt der Geraden durch p (Richtung u) und q (Richtung v), null bei parallelen. */
function schnitt(p, u, q, v) { const n = u[0] * v[1] - u[1] * v[0]; if (Math.abs(n) < 0.05) return null; const t = ((q[0] - p[0]) * v[1] - (q[1] - p[1]) * v[0]) / n; return [p[0] + u[0] * t, p[1] + u[1] * t]; }

/** Ist der Umriss ein brauchbarer Raum: keine winzige Wand, keine Überschneidung, gleiche Umlaufrichtung wie vorher? */
export function gueltig(poly, vorher) {
  const n = poly.length; if (n < 3 || flaeche(poly) * flaeche(vorher) <= 0 || Math.abs(flaeche(poly)) < 0.5) return false;
  for (let i = 0; i < n; i++) {
    const a = poly[i], b = poly[(i + 1) % n]; if (abstand(a, b) < 0.05) return false;
    for (let j = i + 2; j < n; j++) if ((j + 1) % n !== i && kreuzt(a, b, poly[j], poly[(j + 1) % n])) return false;
    for (let j = 0; j < n; j++) if (j !== i && j !== (i + 1) % n) { const l = abstand(a, b), t = ((poly[j][0] - a[0]) * (b[0] - a[0]) + (poly[j][1] - a[1]) * (b[1] - a[1])) / l; if (t > 0.01 && t < l - 0.01 && Math.abs((poly[j][0] - a[0]) * (b[1] - a[1]) - (poly[j][1] - a[1]) * (b[0] - a[0])) / l < 0.01) return false; }
  }
  return true;
}

/**
 * Schiebt Wand i um d Meter in den Raum (negativ: nach außen). Nachbarwände wachsen mit; liegt ein Nachbar
 * in derselben Flucht (nach dem Teilen), entsteht ein Absatz. `herkunft` nennt zu jeder neuen Wand die alte, -1 für neue.
 */
export function wandVersetzen(poly, i, d) {
  const W = waende(poly), n = poly.length, w = W[i], v = W[(i - 1 + n) % n], h = W[(i + 1) % n], p = [w.a[0] + w.n[0] * d, w.a[1] + w.n[1] * d];
  const a = schnitt(p, w.u, v.a, v.u), b = schnitt(p, w.u, h.a, h.u), P = [], H = [];
  for (let k = 0; k < n; k++) {
    if (k === i) { if (!a) { P.push(w.a); H.push(-1); } P.push(a || p); H.push(i); if (!b) { P.push([w.b[0] + w.n[0] * d, w.b[1] + w.n[1] * d]); H.push(-1); } }
    else { P.push(k === (i + 1) % n && b ? b : poly[k]); H.push(k); }
  }
  // Verschwindet dabei ein Absatz, fallen seine beiden Enden zusammen.
  for (let k = P.length - 1; k >= 0 && P.length > 3; k--) if (abstand(P[k], P[(k + 1) % P.length]) < 0.03) { P.splice(k, 1); H.splice(k, 1); }
  return { umriss: P, herkunft: H };
}

/** Teilt Wand i an der Stelle s, damit sich beide Hälften einzeln verschieben lassen. */
export function wandTeilen(poly, i, s) {
  const w = waende(poly)[i], P = [...poly], H = poly.map((_, k) => k);
  P.splice(i + 1, 0, [w.a[0] + w.u[0] * s, w.a[1] + w.u[1] * s]); H.splice(i + 1, 0, i); return { umriss: P, herkunft: H };
}

/** Überträgt Strecken auf Wänden (Türen, Fenster, Lücken: wand, von, breite) auf einen geänderten Umriss. Was nicht mehr passt, fehlt im Ergebnis. */
export function mitnehmen(L, alt, { umriss, herkunft }) {
  const A = waende(alt), N = waende(umriss), aus = [];
  for (const o of L) for (let k = 0; k < N.length; k++) if (herkunft[k] === o.wand) {
    const s = (A[o.wand].a[0] - N[k].a[0]) * N[k].u[0] + (A[o.wand].a[1] - N[k].a[1]) * N[k].u[1], von = o.von + s;
    if (von > -0.005 && von + o.breite < N[k].laenge + 0.005) { aus.push({ ...o, wand: k, von: Math.max(0, von) }); break; }
  }
  return aus;
}

/** Welche Wand liegt einem Punkt am nächsten? */
export function naechsteWand(poly, [x, z]) {
  let best = -1, weit = Infinity;
  waende(poly).forEach((w, i) => { const s = Math.min(w.laenge, Math.max(0, (x - w.a[0]) * w.u[0] + (z - w.a[1]) * w.u[1])), d = Math.hypot(w.a[0] + w.u[0] * s - x, w.a[1] + w.u[1] * s - z); if (d < weit) { weit = d; best = i; } });
  return { wand: best, abstand: weit };
}
