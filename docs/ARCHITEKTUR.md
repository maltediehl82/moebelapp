# Architektur

## Grundsatz

Alles läuft auf dem Handy: Aufnahme, Umwandlung, Aufmaß und Umräumen. Kein Server, keine Anmeldung, keine laufenden Kosten, und Aufnahmen aus der Wohnung verlassen das Gerät nicht. Dafür nehmen wir Abstriche bei der Qualität in Kauf.

Umwandlung und Ansicht verbindet nur ein Ordner mit einer Beschreibung (`szene.json`) und 3D-Modellen (`.glb`). Beide lassen sich so unabhängig weiterentwickeln.

## Geplante Umwandlung

1. **Bilder wählen:** scharfe Einzelbilder aus dem Video ziehen.
2. **Kameraweg berechnen:** Standpunkte aus den Bildern, daraus Umriss, Wände, Fenster und Türen. Das Ergebnis hat noch keinen Maßstab (`"massstab": "offen"`).
3. **Gegenstände erkennen:** jedes Möbel in den Bildern freistellen und benennen.
4. **Möbel nachbauen:** kantige Möbel als Körper in gemessener Größe mit den echten Bildern aus dem Video, weiche Formen mit einem kleinen Modell. Kandidat ist TripoSR (MIT-Lizenz).
5. **Hülle füllen:** Wand und Boden hinter den Möbeln ergänzen.
6. **Funktionen zuordnen:** Lampen und Fernseher schaltbar machen.
7. **Aufmaß:** Der Nutzer bestätigt oder berichtigt den vorgeschlagenen Meter. Erst danach lassen sich neue Möbel einfügen.

Offene Risiken: Rechenzeit und Speicher auf einfachen Handys, erfundene Rückseiten, glatte weiße Wände ohne Anhaltspunkte, Spiegel und Glas. Der erste Schritt ist deshalb ein Versuch mit einem echten Raumvideo.

## Erster Versuch mit echten Fotos (28.12.2026)

Vier Weitwinkelfotos eines Schlafzimmers, etwa 60 von Hand abgelesene Punkte. Ein gemeinsamer Ausgleich für Kameras, Brennweite und Raummaße traf die Punkte im Median auf rund 3 Pixel genau und fand von verschiedenen Startwerten aus dieselbe Lösung. Maßstab: Türbreite 0,80 m. Flache Fronten, Bilder, Boden und Bett ließen sich danach aus den Fotos entzerren.

Folgerung für die App: Rechnen und Entzerren sind leicht genug fürs Handy. Schwer ist das Finden der Punkte. Erster Schritt ist deshalb eine geführte Umwandlung, in der der Nutzer Raumecken und Möbelfronten antippt. Danach übernimmt eine Erkennung diese Schritte nach und nach. Fotos und Szene des Versuchs liegen aus Datenschutzgründen nicht im Repository.

## Aufmaß

`massstab.js` schätzt den Maßstab aus üblichen Höhen (Türbreite 80 cm, Türhöhe, Esstisch, Stuhl, Raum) mit einem gewichteten Median und legt danach eine Messlatte von einem Meter in den Raum. Bestätigt der Nutzer eine andere Strecke, wird die ganze Szene gleichmäßig vergrößert oder verkleinert. Eigene Möbel behalten ihre eingetragenen Maße. Der Faktor steht in `anordnung.json`, `szene.json` bleibt unverändert.

## Sicherung

Eine ZIP-Datei mit `sicherung.json` (Kennzeichen, Fassung) und den Ordnern `raeume/<id>` und `moebel/<id>`. Gespeichert und geöffnet wird über den Speicherdialog von Android. So stehen Gerätespeicher und alle eingerichteten Cloud-Dienste zur Wahl, ohne eigene Anmeldung, Schlüssel oder Server. Beim Laden wird nichts überschrieben, und nur Pfade nach diesem Schema werden ausgepackt.

## Format `szene.json`, Fassung 1

Maße in Metern, y zeigt nach oben, der Grundriss liegt in x/z, `drehung` in Grad um die Hochachse. Beispiel: `app/src/main/assets/viewer/demo/szene.json`.

- `massstab` (optional): `offen`, solange die Maße nur Verhältnisse sind. Ohne Angabe gelten sie als Meter.
- `raum.umriss`: Eckpunkte `[x, z]` in Reihenfolge, beliebig viele, auch einspringende Ecken
- `raum.hoehe`, `wandfarbe`, `bodenfarbe`
- `raum.oeffnungen[]`: `wand` (Nummer der Strecke ab Eckpunkt), `von`, `breite`, `unten`, `hoehe`, `art` (`fenster` oder `tuer`)
  - Türen zusätzlich: `offen`, `winkel`, `scharnier` (`links`/`rechts`), `rahmenfarbe`, `glatt`
- `raum.bodenbild` (optional): `datei`, `breite`, `tiefe`; Foto des Bodens, wird gespiegelt wiederholt
- `raum.huelle` (optional): GLB in Raumkoordinaten, ersetzt die gezeichneten Wände. Der Umriss bleibt für Zusammenstöße maßgeblich.
- `start`: `x`, `z` und Blickpunkt `blick` `[x, y, z]`
- `gegenstaende[]`:
  - `id`, `name`, `masse` `[Breite, Höhe, Tiefe]`, `position` (Bodenmitte), `drehung`
  - `modell`: GLB-Datei, Vorderseite nach +z, wird auf `masse` gebracht. Oder `bauart`: eingebautes Möbel aus `bauarten.js`
  - `halt`: `boden` (Vorgabe), `wand` oder `decke`
  - `klein`: lässt sich auf andere Möbel stellen. `ablage`: trägt kleine Gegenstände
  - `funktion`: `licht` (Materialien im GLB, deren Name mit `leuchtet` beginnt, strahlen mit). Ein schaltbarer Fernseher geht bisher nur mit der eingebauten Bauart

Legt man einen solchen Ordner unter `daten/raeume/<id>/szene/` ab, bietet die App den Raum zum Betreten an.
