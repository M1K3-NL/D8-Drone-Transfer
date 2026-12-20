# D8 Drone Transfer

Android-app voor het converteren van DJI MP4-video naar H.264 MP4 met 25 fps en aansluitende FTP-upload.

## Werkwijze

1. Download met DJI Fly de videobestanden naar je Android-telefoon.
2. Open de app en vul de FTP-instellingen in.
3. Selecteer een of meerdere MP4-bestanden.
4. De app converteert de bestanden achtereenvolgens en uploadt ze daarna.

## Techniek

- Media3 Transformer met FrameDropEffect 25 fps.
- MP4 met H.264-uitvoer, originele resolutie, ongewijzigde afspeelsnelheid.
- Passieve FTP-upload in binaire modus met tijdelijke bestandsnaam en formaatcontrole.
- Wachtwoord lokaal versleuteld via Android Keystore.
- Uitvoer blijft lokaal bewaard bij FTP-fouten.

## Huidige beperkingen

- Handmatige selectie van DJI Fly-downloads, nog geen rechtstreekse droneverbinding.
- Verwerking zolang de app actief blijft; nog geen foregroundservice voor betrouwbare achtergrondverwerking.
- FTP is onversleuteld. FTPS en SFTP worden niet ondersteund.
- Uitvoerframerate en compatibiliteit met het persbureau moeten worden getest met echte DJI-opnamen.
- Debug-APK van GitHub Actions is voor testdoeleinden. Voor blijvende updates is een vaste signing key vereist.

## Build

Open GitHub Actions > Android APK en download na een geslaagde build de APK uit het artifact D8-Drone-Transfer-debug.

Lokaal zijn Android SDK 35, JDK 17 en Gradle 8.9 vereist: `gradle :app:assembleDebug`.
