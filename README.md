# Möbelapp

Android-App, die aus Fotos oder Videos eines Raums ein begehbares 3D-Modell macht. Darin lässt sich die vorhandene Einrichtung verschieben und bedienen, und neue Möbel lassen sich vor dem Kauf in Originalgröße dazustellen.

## Stand: 0.5.0

| Bereich | Stand |
|---|---|
| Räume anlegen, Video aufnehmen, Fotos und Videos auswählen | fertig |
| Raum begehen, Möbel ziehen, drehen, entfernen und jederzeit zurückholen, Rückgängig | fertig, an der Beispielwohnung |
| Eigene Maße (Breite, Höhe, Tiefe) für jeden Gegenstand, jederzeit änderbar | fertig |
| Lampen, Fernseher und Türen bedienen, Tag und Abend | fertig, an der Beispielwohnung |
| Neues Möbel aus einem Foto: Front entzerren, Maße werden vorgeschätzt, in den Raum stellen | fertig als Körper in Originalgröße mit Foto auf der Front |
| Aufmaß: vorgeschlagener Meter als Messlatte im Raum, Enden ziehen oder bekannte Länge eintragen | fertig |
| Räume einzeln oder gesammelt sichern und laden, auf dem Handy oder in der eigenen Cloud (über den Android-Speicherdialog) | fertig, von Hand |
| **Eigene Aufnahmen in ein 3D-Modell umwandeln** | **offen**, soll vollständig auf dem Handy laufen |
| Neues Möbel als echtes 3D-Modell aus dem Bild | offen, ebenfalls auf dem Handy |

Wie die Umwandlung geplant ist und welches Dateiformat die Raumansicht liest, steht in [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md).

## Aufbau

- `app/src/main/java/app/moebelapp/`: App in Kotlin mit Jetpack Compose
- `app/src/main/assets/viewer/`: 3D-Raumansicht mit three.js, läuft ohne Internet in einer WebView
- `app/src/test/`, `app/src/androidTest/`: Tests der App
- `viewer-tests/`: Tests der Raumansicht
- `signatur/test.keystore`: öffentlicher Schlüssel **nur** für Testfassungen

## Bauen

Android Studio öffnen oder `./gradlew assembleDebug` aufrufen (JDK 17 oder neuer). GitHub baut nach jedem Hochladen selbst: unter **Actions**, neuester Lauf, liegt `moebelapp-testfassung` mit der APK-Datei.

Raumansicht am Rechner: `python3 -m http.server -d app/src/main/assets/viewer`, dann `http://localhost:8000` öffnen.

## Fremde Bestandteile

three.js 0.180.0 (MIT), Lizenztext unter `app/src/main/assets/viewer/vendor/`.
