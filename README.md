# band4-navi

Use the Huawei Band 4 as a simple navigation display. (Anleitung auf Deutsch.)

Die Android-App holt sich die Abbiegehinweise von [CoMaps](https://www.comaps.app), kürzt sie und schickt sie als normale Benachrichtigung weiter. [Gadgetbridge](https://gadgetbridge.org) überträgt sie auf das Band. Huawei Health wird nicht gebraucht.

```
CoMaps  →  Band 4 Navi  →  Gadgetbridge  →  Huawei Band 4
                                            LINKS 200m
                                            Müllerstraße
```

**Stand:** Frühe Version. Benachrichtigungen und Abbiegehinweise sind mit einem Band 4 (ADS-B29) und Android 12 zu Fuß getestet.

## Warum nur CoMaps?

CoMaps stellt Richtung, Entfernung und Straße über eine eigene Schnittstelle bereit. Bei Google Maps und OsmAnd müsste die App Benachrichtigungen mitlesen. Google Play Protect blockiert in vielen Ländern die Installation heruntergeladener Apps mit diesem Recht.

## Installieren

1. Installiere Gadgetbridge und koppel das Band.
2. Installiere CoMaps, **bevor** du diese App installierst. Sonst kann Android die Freigabe eventuell nicht zuordnen. Lade in CoMaps die Karte deiner Region.
3. Öffne auf GitHub **Actions**, dann den neuesten grünen Lauf, und lade unter **Artifacts** die Datei `band4-navi-<Version>` herunter, zum Beispiel `band4-navi-0.3.1-build4`. Dafür musst du bei GitHub angemeldet sein.
4. Entpacke die ZIP-Datei und installiere die APK darin. Sie heißt genauso. Dieselbe Versionsnummer steht ganz oben in der App.
5. Öffne die App und arbeite die Punkte unter **Einrichtung** ab.

### Einstellungen in Gadgetbridge

- Geräteeinstellungen des Bands: Benachrichtigungen einschalten.
- Allgemeine Benachrichtigungs-Einstellungen: Weiterleiten auch bei eingeschaltetem Bildschirm erlauben. Sonst kommt nur etwas an, wenn das Handy gesperrt ist.
- „Band 4 Navi“ darf in der App-Liste nicht ausgeschlossen sein.

## Testen

Tippe auf **In 8 Sekunden senden** und sperre das Handy. Auf dem Band sollten „LINKS 200m“ und „Müllerstraße“ erscheinen. Fehlen die Umlaute, schalte **Umlaute ersetzen** ein.

### Testfahrt ohne Laufen

**Testfahrt starten** spielt eine erfundene Strecke im Zeitraffer ab: abbiegen, verlaufen, neue Route und Ziel. Die Daten laufen durch denselben Code wie die echten Hinweise von CoMaps. Sperre nach dem Antippen das Handy, los geht es nach 8 Sekunden.

Ob CoMaps selbst richtig navigiert, zeigt die Testfahrt nicht. Dafür gibt es Apps, die dem Handy einen falschen Standort vorgeben, zum Beispiel [GeoJoystick](https://f-droid.org/packages/com.k2040.geojoystick/) aus F-Droid.

## Navigieren

1. Tippe auf **Start und CoMaps öffnen**.
2. Starte deine Route in CoMaps.
3. Am Ziel beendet sich die App nach 5 Minuten selbst. Vorher geht es über **Beenden** in der Benachrichtigung. Kommt 30 Minuten lang nichts von CoMaps, endet sie ebenfalls.

Schalte in CoMaps unter *Einstellungen → Navigation* die **Automatische Routenneuberechnung** ein. Sonst bekommst du nach dem Verlaufen keine neue Route.

### Was auf dem Band erscheint

| Meldung | Bedeutung |
|---|---|
| `ABBIEGEN 80m` | Zu Fuß nennt CoMaps die Richtung erst 20 m vorher |
| `LINKS 20m` | Jetzt gleich abbiegen |
| `LINKS 200m`, `LINKS 50m` | Mit dem Rad ist die Richtung früher bekannt |
| `FALSCHER WEG` | Du hast die Route verlassen |
| `NEUE ROUTE` | CoMaps hat neu berechnet |
| `ROUTE OK` | Du bist zurück auf der alten Route |
| `ZIEL 80m`, `ZIEL ERREICHT` | Ankunft |
| `NOCH 300m` | Nur mit **Unterwegs auffrischen** |

Das Band zeigt beim Armheben immer das Zifferblatt. Die letzten Hinweise stehen dort in der Nachrichtenliste.

Kommt nichts auf dem Band an, zeigt der Abschnitt **Zur Fehlersuche**, was die App zuletzt gelesen und gesendet hat.

Schau beim Fahren nicht auf das Band, wenn es die Verkehrslage nicht zulässt.

## Datenschutz

- Die App hat **keine Internet-Berechtigung** und **keinen Zugriff auf Benachrichtigungen**. Jeder Bau prüft das.
- Sie liest nur die Navigationsdaten von CoMaps, und nur nach deiner Freigabe.
- Gelesene Hinweise liegen nur im Arbeitsspeicher.

## Selbst bauen

```
./gradlew testDebugUnitTest assembleDebug
```

Dafür brauchst du JDK 17 und das Android-SDK. Android Studio bringt beides mit.

### Updates ohne Deinstallieren

GitHub signiert jeden Bau mit einem neuen Debug-Schlüssel. Android lehnt ein Update mit anderem Schlüssel ab, dann musst du die alte App vorher deinstallieren. Mit einem eigenen Schlüssel entfällt das:

1. Schlüssel erzeugen:
   ```
   keytool -genkeypair -keystore signing.p12 -storetype PKCS12 -alias band4navi -keyalg RSA -keysize 3072 -validity 10000
   ```
2. Auf GitHub unter *Settings → Secrets and variables → Actions* zwei Secrets anlegen:
   - `SIGNING_KEYSTORE_BASE64`: Ausgabe von `base64 -w0 signing.p12`
   - `SIGNING_KEYSTORE_PASSWORD`: das gewählte Passwort
3. `signing.p12` sicher aufbewahren und **nie** ins Repository legen.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `NavService.kt` | läuft während der Navigation und reagiert auf Änderungen |
| `CoMaps.kt` | fragt die CoMaps-Schnittstelle ab |
| `core/CoMapsMapper.kt` | übersetzt die Werte in einen Hinweis |
| `core/NavTracker.kt` | entscheidet, wann das Band vibriert |
| `core/Simulation.kt` | erfundene Strecke für die Testfahrt |
| `core/BandFormatter.kt` | kürzt den Text für das Display |
| `BandNotifier.kt` | sendet die Benachrichtigung |

## Lizenz

[Apache License 2.0](LICENSE). Das Projekt gehört nicht zu Huawei, CoMaps oder Gadgetbridge und enthält keinen Code daraus.
