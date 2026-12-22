# band4-navi

Use the Huawei Band 4 as a simple navigation display. (Anleitung auf Deutsch.)

Die Android-App holt sich die Abbiegehinweise von [CoMaps](https://www.comaps.app), kürzt sie und schickt sie als normale Benachrichtigung weiter. [Gadgetbridge](https://gadgetbridge.org) überträgt sie auf das Band. Huawei Health wird nicht gebraucht.

```
CoMaps  →  Band 4 Navi  →  Gadgetbridge  →  Huawei Band 4
                                            LINKS 200m
                                            Müllerstraße
```

**Stand:** Version 1.0. Getestet mit einem Band 4 (ADS-B29) und Android 12, zu Fuß und mit der Testfahrt.

## Warum nur CoMaps?

CoMaps stellt Richtung, Entfernung und Straße über eine eigene Schnittstelle bereit. Bei Google Maps und OsmAnd müsste die App Benachrichtigungen mitlesen. Google Play Protect blockiert in vielen Ländern die Installation heruntergeladener Apps mit diesem Recht.

## Installieren

1. Installiere Gadgetbridge und koppel das Band.
2. Installiere CoMaps, **bevor** du diese App installierst. Sonst kann Android die Freigabe eventuell nicht zuordnen. Lade in CoMaps die Karte deiner Region.
3. Lade auf der Seite **[Neueste Version](https://github.com/DanielJLima/band4-navi/releases/latest)** unter *Assets* die Datei `band4-navi-<Version>.apk` herunter.
4. Installiere sie. Dieselbe Versionsnummer steht ganz oben in der App.
5. Öffne die App und arbeite die Punkte unter **Einrichtung** ab.

### Einstellungen in Gadgetbridge

- Geräteeinstellungen des Bands: Benachrichtigungen einschalten.
- Allgemeine Benachrichtigungs-Einstellungen: Weiterleiten auch bei eingeschaltetem Bildschirm erlauben. Sonst kommt nur etwas an, wenn das Handy gesperrt ist.
- „Band 4 Navi“ darf in der App-Liste nicht ausgeschlossen sein.

## Testen

Tippe auf **In 8 Sekunden senden** und sperre das Handy. Auf dem Band sollten „LINKS 200m“ und „Müllerstraße“ erscheinen. Fehlen die Umlaute, schalte **Umlaute ersetzen** ein.

### Testfahrt ohne Laufen

**Testfahrt starten** spielt eine erfundene Strecke im Zeitraffer ab: abbiegen, verlaufen, neue Route und Ziel. Die Daten laufen durch denselben Code wie die echten Hinweise von CoMaps. Sperre nach dem Antippen das Handy, los geht es nach 8 Sekunden. Die Meldungen sind nummeriert, zum Beispiel `3/8`.

Ob CoMaps selbst richtig navigiert, zeigt die Testfahrt nicht. Dafür gibt es Apps, die dem Handy einen falschen Standort vorgeben, zum Beispiel [GeoJoystick](https://f-droid.org/packages/com.k2040.geojoystick/) aus F-Droid.

## Navigieren

1. Tippe auf **START und CoMaps öffnen**. Die Anzeige oben wird gelb: **BEREIT**.
2. Starte deine Route in CoMaps. Sobald CoMaps navigiert, wird die Anzeige grün: **NAVIGIERT**.
3. Die App bleibt danach bereit, auch für die nächste Route. Beenden geht über den großen Knopf oder über **Beenden** in der Benachrichtigung. Ohne Navigation endet die Bereitschaft nach 4 Stunden von selbst.

Steht oben rot **AUS**, bekommt das Band keine Hinweise.

**Schneller starten:** Halte das App-Symbol gedrückt und zieh **Navi Start** auf den Startbildschirm. Ein Tipp darauf startet die App und öffnet CoMaps in einem Schritt. Nimmst du dieses Symbol statt des CoMaps-Symbols, kannst du den Start nicht mehr vergessen.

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

Zwischen zwei Meldungen liegen mindestens 5 Sekunden, damit das Band jede anzeigen kann. „FALSCHER WEG“ wartet 5 Sekunden: Hat CoMaps bis dahin neu berechnet, kommt nur „NEUE ROUTE“.

Das Band zeigt beim Armheben immer das Zifferblatt. Die letzten Hinweise stehen dort in der Nachrichtenliste.

Kommt nichts auf dem Band an, zeigt der Abschnitt **Zur Fehlersuche**, was die App zuletzt gelesen und wann sie was gesendet hat.

### Protokoll

Die App schreibt ein Protokoll mit allem, was CoMaps liefert, jeder Entscheidung und jeder Meldung ans Band. Es liegt nur im privaten Speicher der App, höchstens etwa 2 MB, ältere Einträge fallen weg. Über **Protokoll speichern …** legst du es als Textdatei ab, zum Beispiel in Downloads, und kannst es weitergeben. Es enthält Straßennamen und Uhrzeiten, also ungefähr, wo du unterwegs warst. Abschalten und Löschen geht im selben Abschnitt.

| Kürzel | Bedeutung |
|---|---|
| `COMAPS` | Rohdaten von CoMaps, mit Herkunft: `Meldung` von CoMaps, `Nachfrage` der App |
| `NOTIZ` | Entscheidung, etwa Ruhepause nach dem Abbiegen oder Ankunft |
| `MELDUNG` | Hinweis, den die App schicken will |
| `WARTE` | Meldung verworfen oder ersetzt, weil sie überholt war |
| `SENDE` | Meldung, die tatsächlich ans Band ging |
| `DIENST`, `PHASE` | Start, Ende, bereit oder navigiert |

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

Android nimmt ein Update nur an, wenn es mit demselben Schlüssel signiert ist. Ohne eigenen Schlüssel benutzt GitHub bei jedem Bau einen neuen, dann musst du die alte App vorher deinstallieren. Einen eigenen Schlüssel richtest du einmal ein:

1. Öffne in Windows die **PowerShell**, füge diesen Block ein und drücke Enter:
   ```powershell
   & {
     $ErrorActionPreference = 'Stop'
     $dir = Join-Path $HOME 'band4-navi-schluessel'
     $file = Join-Path $dir 'signing.p12'
     if (Test-Path $file) { Write-Host "Es gibt schon einen Schluessel: $file"; return }
     New-Item -ItemType Directory -Force $dir | Out-Null
     $bytes = New-Object byte[] 24
     [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
     $password = [BitConverter]::ToString($bytes) -replace '-', ''
     $secure = ConvertTo-SecureString $password -AsPlainText -Force
     $cert = New-SelfSignedCertificate -Type Custom -Subject 'CN=band4-navi' -KeyAlgorithm RSA -KeyLength 3072 -KeyExportPolicy Exportable -NotAfter (Get-Date).AddYears(30) -CertStoreLocation 'Cert:\CurrentUser\My'
     Export-PfxCertificate -Cert $cert -FilePath $file -Password $secure | Out-Null
     Remove-Item "Cert:\CurrentUser\My\$($cert.Thumbprint)"
     Set-Clipboard ([Convert]::ToBase64String([IO.File]::ReadAllBytes($file)))
     Read-Host '1) SIGNING_KEYSTORE_BASE64 ist kopiert. Bei GitHub einfuegen, dann hier Enter'
     Set-Clipboard $password
     Read-Host '2) SIGNING_KEYSTORE_PASSWORD ist kopiert. Bei GitHub und im Passwortmanager einfuegen, dann Enter'
     Set-Clipboard ' '
     Write-Host "Fertig. Sichere diese Datei: $file"
   }
   ```
2. Lege auf GitHub unter *Settings → Secrets and variables → Actions → New repository secret* nacheinander die beiden Secrets an. Den Wert hat das Skript jeweils schon in die Zwischenablage kopiert.
3. Sichere `signing.p12` und das Passwort an einem zweiten Ort. Gehen sie verloren, musst du die App einmal deinstallieren. Lege sie **nie** ins Repository.

Ob der eigene Schlüssel benutzt wurde, steht in der Zusammenfassung jedes Baus auf GitHub.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `NavService.kt` | läuft während der Navigation und reagiert auf Änderungen |
| `CoMaps.kt` | fragt die CoMaps-Schnittstelle ab |
| `core/CoMapsMapper.kt` | übersetzt die Werte in einen Hinweis |
| `core/NavTracker.kt` | entscheidet, wann das Band vibriert |
| `core/AlertQueue.kt` | sorgt für Abstand zwischen den Meldungen |
| `EventLog.kt` | Protokoll für die Fehlersuche |
| `core/Simulation.kt` | erfundene Strecke für die Testfahrt |
| `core/BandFormatter.kt` | kürzt den Text für das Display |
| `BandNotifier.kt` | sendet die Benachrichtigung |

## Neue Version veröffentlichen

1. In `app/build.gradle.kts` steht unter `releaseVersion` die nächste Version, etwa `1.1.0`.
2. In `CHANGELOG.md` einen Abschnitt `## 1.1.0` mit den Änderungen ergänzen.
3. Auf GitHub unter *Releases → Draft a new release* bei *Choose a tag* `v1.1.0` eintippen, *Create new tag* wählen, Ziel `main`, und **Publish release** klicken. Titel und Beschreibung füllt GitHub selbst aus. Alternativ lokal `git tag v1.1.0 && git push origin v1.1.0`.

GitHub baut die APK dann mit dem eigenen Schlüssel und legt sie auf der Release-Seite ab. Ohne Tag entstehen Testbauten wie `1.1.0-build12`. Sie liegen nur unter *Actions*.

## Lizenz

[Apache License 2.0](LICENSE). Das Projekt gehört nicht zu Huawei, CoMaps oder Gadgetbridge und enthält keinen Code daraus.
