# Architektur

## Aufteilung

Das Handy übernimmt Aufnahme, Ansicht und Umräumen. Die Umwandlung in 3D braucht große KI-Modelle, die nicht auf ein Handy passen, und läuft deshalb auf einem Server. Dazwischen liegt nur ein Ordner mit einer Beschreibung (`szene.json`) und 3D-Modellen (`.glb`). Beide Seiten lassen sich so unabhängig weiterentwickeln.

## Geplante Umwandlung

1. **Bilder wählen:** scharfe Einzelbilder aus dem Video ziehen.
2. **Kameraweg berechnen:** Standpunkte und Maße des Raums aus den Bildern, daraus Umriss, Wände, Fenster und Türen. Den Maßstab liefert eine bekannte Strecke, die der Nutzer angibt (etwa die Türbreite).
3. **Gegenstände erkennen:** jedes Möbel in allen Bildern freistellen und benennen.
4. **Möbel als 3D-Modell:** je Gegenstand ein vollständiges Modell erzeugen, auch die nicht sichtbaren Seiten. Kandidat ist SAM 3D Objects: ein Bild plus Maske ergibt ein GLB-Modell. Für eigenen Betrieb sind 32 GB Grafikspeicher nötig, es gibt aber auch Anbieter mit Abrechnung je Modell.
5. **Hülle füllen:** Wand und Boden hinter den Möbeln ergänzen, damit beim Verschieben keine Löcher erscheinen.
6. **Funktionen zuordnen:** Lampen und Fernseher anhand der Erkennung schaltbar machen.

Offene Risiken: erfundene Rückseiten, glatte weiße Wände ohne Anhaltspunkte, Spiegel und Glas, eingebranntes Licht in den Farben der Möbel. Vor dem Bau des Servers gehört deshalb ein Versuch mit zwei oder drei echten Räumen.

Vor der Veröffentlichung nötig: Datenschutzerklärung und Einwilligung (Aufnahmen aus Wohnungen verlassen das Handy), Löschfristen, Lizenzprüfung aller verwendeten Modelle.

## Format `szene.json`, Fassung 1

Maße in Metern, y zeigt nach oben, der Grundriss liegt in x/z, `drehung` in Grad um die Hochachse. Beispiel: `app/src/main/assets/viewer/demo/szene.json`.

- `raum.umriss`: Eckpunkte `[x, z]` in Reihenfolge, beliebig viele, auch einspringende Ecken
- `raum.hoehe`, `wandfarbe`, `bodenfarbe`
- `raum.oeffnungen[]`: `wand` (Nummer der Strecke ab Eckpunkt), `von`, `breite`, `unten`, `hoehe`, `art` (`fenster` oder `tuer`)
- `raum.huelle` (optional): GLB in Raumkoordinaten, ersetzt die gezeichneten Wände. Der Umriss bleibt für Zusammenstöße maßgeblich.
- `start`: `x`, `z` und Blickpunkt `blick` `[x, y, z]`
- `gegenstaende[]`:
  - `id`, `name`, `masse` `[Breite, Höhe, Tiefe]`, `position` (Bodenmitte), `drehung`
  - `modell`: GLB-Datei, Vorderseite nach +z, wird auf `masse` gebracht. Oder `bauart`: eingebautes Möbel aus `bauarten.js`
  - `halt`: `boden` (Vorgabe), `wand` oder `decke`
  - `klein`: lässt sich auf andere Möbel stellen. `ablage`: trägt kleine Gegenstände
  - `funktion`: `licht`. Ein schaltbarer Fernseher geht bisher nur mit der eingebauten Bauart

Legt man einen solchen Ordner unter `daten/raeume/<id>/szene/` ab, bietet die App den Raum zum Betreten an.
