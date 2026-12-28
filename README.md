# Möbelapp

Android-App, die aus Fotos oder Videos eines Raums ein begehbares 3D-Modell macht. Darin lässt sich die vorhandene Einrichtung verschieben und bedienen, und neue Möbel lassen sich vor dem Kauf in Originalgröße dazustellen.

## Stand: 0.6.0

| Bereich | Stand |
|---|---|
| Räume anlegen, Video aufnehmen, Fotos und Videos auswählen | fertig |
| Raum begehen, Möbel ziehen, drehen, entfernen und jederzeit zurückholen, Rückgängig | fertig, an der Beispielwohnung |
| Eigene Maße (Breite, Höhe, Tiefe) für jeden Gegenstand, jederzeit änderbar | fertig |
| Lampen, Fernseher und Türen bedienen, Tag und Abend | fertig, an der Beispielwohnung |
| Neues Möbel aus einem Foto: Front entzerren, Maße werden vorgeschätzt, in den Raum stellen | fertig als Körper in Originalgröße mit Foto auf der Front |
| Aufmaß: vorgeschlagener Meter als Messlatte im Raum, Enden ziehen oder bekannte Länge eintragen | fertig |
| Räume einzeln oder gesammelt sichern und laden, auf dem Handy oder in der eigenen Cloud (über den Android-Speicherdialog) | fertig, von Hand |
| Eigene Fotos und Videos automatisch in einen 3D-Raum umwandeln, vollständig auf dem Handy | erste Fassung: Wände, Fotos auf Wänden und Boden, erkannte Möbel als eingebaute Formen |
| Fehlende Wandstücke melden, Wände ziehen, teilen, bemaßen | fertig |
| Türen und Fenster als bewegliche Teile erkennen | offen, bisher nur auf dem Wandfoto zu sehen |
| Neues Möbel als echtes 3D-Modell aus dem Bild | offen, ebenfalls auf dem Handy |

Wie die Umwandlung arbeitet und welches Dateiformat die Raumansicht liest, steht in [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md).

## Aufbau

- `app/src/main/java/app/moebelapp/`: App in Kotlin mit Jetpack Compose
- `app/src/main/assets/viewer/`: 3D-Raumansicht mit three.js, läuft ohne Internet in einer WebView
- `app/src/test/`, `app/src/androidTest/`: Tests der App
- `app/src/main/java/app/moebelapp/umwandlung/`: Umwandlung, läuft auch am Rechner
- `app/src/main/assets/modelle/`: Netze für Entfernungen und Möbelerkennung
- `umwandlung/pruefstand/`: Umwandlung am Rechner auf einem Bildordner laufen lassen
- `viewer-tests/`: Tests der Raumansicht
- `signatur/test.keystore`: öffentlicher Schlüssel **nur** für Testfassungen

## Bauen

Android Studio öffnen oder `./gradlew assembleDebug` aufrufen (JDK 17 oder neuer). GitHub baut nach jedem Hochladen selbst: unter **Actions**, neuester Lauf, liegt `moebelapp-testfassung` mit der APK-Datei.

Raumansicht am Rechner: `python3 -m http.server -d app/src/main/assets/viewer`, dann `http://localhost:8000` öffnen.

## Fremde Bestandteile

Alle Lizenztexte stehen in `app/src/main/assets/lizenzen.txt` und in der App unter „Lizenzen“. three.js und ONNX Runtime: MIT. OpenCV, Depth Anything V2 Small, D-FINE, AndroidX: Apache 2.0.

**Vor einem Verkauf klären:** D-FINE steht unter Apache 2.0, wurde aber mit der Bildsammlung Objects365 trainiert, die nur für nicht kommerzielle Zwecke angeboten wird. Ob das für die Gewichte etwas bedeutet, ist rechtlich offen. Das Netz steckt hinter der Schnittstelle `Netze` und lässt sich austauschen.
