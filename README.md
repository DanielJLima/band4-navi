# band4-navi

Use the Huawei Band 4 as a simple navigation display. (Anleitung auf Deutsch.)

Die Android-App liest die Abbiegehinweise deiner Navi-App, kürzt sie und schickt sie als normale Benachrichtigung weiter. [Gadgetbridge](https://gadgetbridge.org) überträgt sie auf das Band. Huawei Health wird nicht gebraucht.

```
Navi-App  →  Band 4 Navi  →  Gadgetbridge  →  Huawei Band 4
                                              LINKS 200 m
                                              Müllerstraße
```

**Stand:** Erste Version, noch nicht mit einem echten Band getestet.

## Unterstützte Navi-Apps

| App | Woher die Hinweise kommen | Richtung |
|---|---|---|
| CoMaps | eigene Schnittstelle der App, nach Freigabe | ja |
| OsmAnd | Text der Benachrichtigung | ja (deutsch, englisch) |
| Google Maps | Text der Benachrichtigung | nur, wenn sie im Text steht, sonst „ABBIEGEN“ |

CoMaps ist am zuverlässigsten, weil nichts aus Texten erraten werden muss.

## Installieren

1. Installiere Gadgetbridge und koppel das Band.
2. Installiere CoMaps, **bevor** du diese App installierst. Sonst kann Android die Freigabe eventuell nicht zuordnen.
3. Öffne auf GitHub **Actions**, dann den neuesten grünen Lauf, und lade unter **Artifacts** `band4-navi-apk` herunter. Dafür musst du bei GitHub angemeldet sein.
4. Entpacke die ZIP-Datei und installiere `band4-navi.apk`.
5. Öffne die App und arbeite die Punkte unter **Einrichtung** ab.

Ab Android 13 sperrt Android den Zugriff auf Benachrichtigungen bei selbst installierten Apps zunächst. Öffne dann *App-Info → ⋮ → Eingeschränkte Einstellungen zulassen*.

### Einstellungen in Gadgetbridge

- Geräteeinstellungen des Bands: Benachrichtigungen einschalten.
- Allgemeine Benachrichtigungs-Einstellungen: Weiterleiten auch bei eingeschaltetem Bildschirm erlauben. Sonst kommt nur etwas an, wenn das Handy gesperrt ist.
- „Band 4 Navi“ darf in der App-Liste nicht ausgeschlossen sein.

## Testen

Tippe auf **In 8 Sekunden senden** und sperre das Handy. Auf dem Band sollten „LINKS 200 m“ und „Müllerstraße“ erscheinen. Fehlen die Umlaute, schalte **Umlaute ersetzen** ein.

Kommt beim Navigieren nichts an, zeigt der Abschnitt **Zur Fehlersuche**, was die App zuletzt gelesen und gesendet hat.

Schau beim Fahren nicht auf das Band, wenn es die Verkehrslage nicht zulässt.

## Datenschutz

- Die App hat **keine Internet-Berechtigung**. Jeder Bau prüft das.
- Android gibt den Zugriff auf Benachrichtigungen nur für alle Apps zusammen. Der Code verwirft alles außer CoMaps, OsmAnd und Google Maps, ohne den Inhalt anzusehen (`NavListenerService.kt`).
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
| `NavListenerService.kt` | empfängt die Benachrichtigungen der Navi-Apps |
| `CoMapsReader.kt` | fragt die CoMaps-Schnittstelle ab |
| `core/HintParsers.kt` | erkennt Richtung, Entfernung und Straße |
| `core/AlertPlanner.kt` | entscheidet, wann das Band vibriert |
| `core/BandFormatter.kt` | kürzt den Text für das Display |
| `BandNotifier.kt` | sendet die Benachrichtigung |

## Lizenz

[Apache License 2.0](LICENSE). Das Projekt gehört nicht zu Huawei, Google, CoMaps, OsmAnd oder Gadgetbridge und enthält keinen Code daraus.
