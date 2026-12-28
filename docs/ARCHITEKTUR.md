# Architektur

## Grundsatz

Alles läuft auf dem Handy: Aufnahme, Umwandlung, Aufmaß und Umräumen. Kein Server, keine Anmeldung, keine laufenden Kosten, und Aufnahmen aus der Wohnung verlassen das Gerät nicht. Dafür nehmen wir Abstriche bei der Qualität in Kauf.

Umwandlung und Ansicht verbindet nur ein Ordner mit einer Beschreibung (`szene.json`) und 3D-Modellen (`.glb`). Beide lassen sich so unabhängig weiterentwickeln.

## Umwandlung

Code in `app/moebelapp/umwandlung`, ohne Android-Klassen, damit derselbe Code am Rechner läuft (`umwandlung/pruefstand`). `Umwandler.kt` und `Einzelbilder.kt` binden ihn in die App ein.

1. **Bilder:** je Videoabschnitt das schärfste Einzelbild, zusammen höchstens 56, dazu bis zu 40 Fotos.
2. **Netze:** Entfernung je Bildpunkt (Depth Anything V2 Small) und Möbelrahmen (D-FINE S).
3. **Kameras:** Raumkanten geben Lot, Wandrichtung und Brennweite. Merkmale (SIFT) mit Entfernungen, gleiche Gegenstände und passende Flächen verbinden die Bilder, ein Bündelausgleich macht sie genau. So lassen sich auch wenige Fotos verbinden, die sich kaum überlappen.
4. **Grundriss:** Wandflächen und freier Blick teilen den Plan in innen und außen (minimaler Schnitt). Rechte Winkel werden vorausgesetzt.
5. **Lücken:** Wandstücke ab 45 cm, für die weder eine Wandfläche noch ein Möbel davor zu sehen war, kommen als `hinweise` in die Szene. App und Ansicht melden sie.
6. **Möbel:** Funde werden im Raum zusammengelegt, gegen die übrigen Bilder geprüft und als eingebaute Bauart in gemessener Größe aufgestellt. Fronten, Bilder und Betten bekommen ihr Foto.
7. **Flächen:** Wände und Boden aus den Fotos, Möbel davor werden herausgerechnet.

Messwerte (28./29.12.2026, zwei Rechenkerne): Kameraorte bei einem Raumvideo im Median 3 cm neben einer Vergleichsrechnung mit pycolmap, vier Weitwinkelfotos alle verbunden. Die Beispielwohnung (7,4 × 5,6 m) kam aus einem gerenderten Video mit 6,9 × 5,0 m heraus, vor dem Aufmaß.

Bekannte Grenzen: schiefe Wände, Spiegel und große Glasflächen, Türen und Fenster nur als Bild, gelegentlich erfundene oder doppelte Kleinmöbel, vereinfachte Möbelformen.

## Aufmaß

`massstab.js` schätzt den Maßstab aus üblichen Höhen (Türbreite 80 cm, Türhöhe, Esstisch, Stuhl, Raum) mit einem gewichteten Median und legt danach eine Messlatte von einem Meter in den Raum. Bestätigt der Nutzer eine andere Strecke, wird die ganze Szene gleichmäßig vergrößert oder verkleinert. Eigene Möbel behalten ihre eingetragenen Maße. Der Faktor steht in `anordnung.json`, `szene.json` bleibt unverändert. Berichtigte Wände stehen ebenfalls dort, unter `raum`.

## Sicherung

Eine ZIP-Datei mit `sicherung.json` (Kennzeichen, Fassung) und den Ordnern `raeume/<id>` und `moebel/<id>`. Gespeichert und geöffnet wird über den Speicherdialog von Android. So stehen Gerätespeicher und alle eingerichteten Cloud-Dienste zur Wahl, ohne eigene Anmeldung, Schlüssel oder Server. Beim Laden wird nichts überschrieben, und nur Pfade nach diesem Schema werden ausgepackt.

## Format `szene.json`, Fassung 1

Maße in Metern, y zeigt nach oben, der Grundriss liegt in x/z, `drehung` in Grad um die Hochachse. Beispiel: `app/src/main/assets/viewer/demo/szene.json`.

- `massstab` (optional): `offen`, solange die Maße nur Verhältnisse sind. `massstabGrund` nennt, woraus sie schon geschätzt wurden. Ohne Angabe gelten sie als Meter.
- `raum.umriss`: Eckpunkte `[x, z]` in Reihenfolge, beliebig viele, auch einspringende Ecken
- `raum.hoehe`, `wandfarbe`, `bodenfarbe`
- `raum.oeffnungen[]`: `wand` (Nummer der Strecke ab Eckpunkt), `von`, `breite`, `unten`, `hoehe`, `art` (`fenster` oder `tuer`)
  - Türen zusätzlich: `offen`, `winkel`, `scharnier` (`links`/`rechts`), `rahmenfarbe`, `glatt`
- `raum.bodenbild` (optional): `datei`, `breite`, `tiefe`; Foto des Bodens, wird gespiegelt wiederholt
  - mit `ganz`: ein Bild für den ganzen Boden, `x` und `z` nennen seine Ecke
- `raum.wandbilder[]` (optional): `wand`, `datei`; Foto über die ganze Wandfläche, vom Raum aus gesehen
- `hinweise[]` (optional): `art` `wand` mit `wand`, `von`, `bis` für nicht gesehene Wandstücke, `art` `bilder` mit `anzahl` für Bilder ohne Anschluss
- `raum.huelle` (optional): GLB in Raumkoordinaten, ersetzt die gezeichneten Wände. Der Umriss bleibt für Zusammenstöße maßgeblich.
- `start`: `x`, `z` und Blickpunkt `blick` `[x, y, z]`
- `gegenstaende[]`:
  - `id`, `name`, `masse` `[Breite, Höhe, Tiefe]`, `position` (Bodenmitte), `drehung`
  - `modell`: GLB-Datei, Vorderseite nach +z, wird auf `masse` gebracht. Oder `bauart`: eingebautes Möbel aus `bauarten.js`
  - `halt`: `boden` (Vorgabe), `wand` oder `decke`
  - `klein`: lässt sich auf andere Möbel stellen. `ablage`: trägt kleine Gegenstände
  - `funktion`: `licht` (Materialien im GLB, deren Name mit `leuchtet` beginnt, strahlen mit). Ein schaltbarer Fernseher geht bisher nur mit der eingebauten Bauart

Legt man einen solchen Ordner unter `daten/raeume/<id>/szene/` ab, bietet die App den Raum zum Betreten an.
