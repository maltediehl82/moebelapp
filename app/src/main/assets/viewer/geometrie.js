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
