# Versuch: Grundriss ohne Handarbeit

Abgelöst durch die Umwandlung in der App, hier nur noch als Vergleichsrechnung.

Vorstufe am Rechner für die Umwandlung in der App. Reihenfolge: `bilder.py` (scharfe Einzelbilder aus `video.mp4`), `sfm.py` (Kameraweg mit pycolmap), `waende.py` (Lot, Wandrichtungen, Grundriss, fehlende Belege).

Ergebnis am 28.12.2026 mit einem 23 Sekunden langen Handyvideo über drei Raumbereiche:

- 110 von 110 Bildern verbunden, 90 s auf zwei Rechenkernen; Wände danach in 4 s
- Wandstücke ohne ausreichenden Beleg werden erkannt und können dem Nutzer gemeldet werden
- Der Maßstab ist vorläufig (Kamerahöhe 1,5 m angenommen)

Gegenprobe mit vier Weitwinkelfotos: Dieses Verfahren verbindet sie nicht, weil sie sich zu wenig überlappen. Dafür ist eine Tiefenschätzung je Foto nötig (Kandidat: Depth Anything V2 Small, Apache 2.0). Möbel soll D-FINE erkennen (Objects365, Apache 2.0).

Aufnahmen und Ergebnisse gehören nicht ins Repository.
