# Welt-Entdecker (Android, MapLibre GL)

Kinderfreundliche Karten-App als Alternative zu Google Earth – komplett Open Source, mit **MapLibre GL** als einziger, stufenloser Karten-Engine.
**Kein Login, keine Werbung, kein Tracking, kein Street View.**

## Funktionen

- **Eine einzige Karten-Engine wie bei Google Earth**: [MapLibre GL Native](https://maplibre.org/) (Android SDK, OpenGL ES) mit nativer `"projection": { "type": "globe" }` im Style. Die App startet auf einer echten, frei drehbaren **3D-Erdkugel** und geht beim Hineinzoomen **nahtlos und ohne Überblend-Tricks** in die flache Detailkarte über (MapLibre wechselt intern zwischen Zoom 11 und 12 von Globus zu Mercator)
- **Helles Satelliten-Kartenmaterial**: **Esri World Imagery** (Raster-Tiles) als Haupt-Layer – im Globus hell und farbenfroh, im Nahbereich hochauflösende Luftbilder (**keine Straßen**)
- **Hybrid-Labels für Kinder**: Darüber liegt der Raster-Layer **CARTO Voyager only_labels** – Länder, Meere und Städte bleiben in jedem Zoom gut lesbar
- **3D-Gelände**: Kostenlose **AWS Terrarium** Elevation-Tiles (`encoding: "terrarium"`, exaggeration 1.5) – Berge werden im Nahbereich plastisch dargestellt
- **Atmosphäre**: `sky`-Block im Style (blau mit weißem Horizont + Atmosphere-Blend nach Zoom) und dunkelblauer Hintergrund, damit der Weltraum nicht schwarz ist
- **Perfekte Touch-Steuerung**: `rotateGestures`, `zoomGestures`, `tiltGestures` (Zwei-Finger-Pinch/-Drehen/-Kippen) aktiv, `maxPitch` 85, Kompass zum Ausrichten; keine eigenen Overlays mehr, die Gesten blockieren
- Große, einfache Knöpfe: **+ / −** (Zoomen) und **„Wo bin ich?“** (Standort wird nur lokal angezeigt)
- Ortssuche (Nominatim/OpenStreetMap)
- Bunte Marker für gefundene Orte („Du bist hier!“-Punkt für den eigenen Standort), Info-Fenster per Tipp auf den Marker
- Info-Dialog mit Datenschutz-Hinweisen und **Versionsanzeige** (zum Gegenprüfen der installierten Version)

## Datenschutz

- Es werden **keine Daten gesammelt** – kein Login, keine Werbung, kein Analytics.
- `INTERNET` wird nur für die Kartenkacheln (Esri World Imagery, CARTO Labels, AWS Terrarium Gelände) und die Nominatim-Ortssuche verwendet.
- Standort (`ACCESS_FINE/COARSE_LOCATION`) wird nur auf Knopfdruck lokal auf der Karte angezeigt, nie gespeichert oder übertragen.
- Der Kachel-Cache von MapLibre liegt im privaten App-Speicher, daher ist **keine Speicher-Permission** nötig.

## Projektstruktur

```
.github/workflows/build-apk.yaml   # GitHub Actions: baut app-debug.apk bei Push auf main/master
app/
  build.gradle.kts                # AGP 8.9.3, compileSdk 35, Kotlin 2.0.21, Compose BOM 2024.06.00, MapLibre android-sdk-opengl 2026.11.2-globe, minSdk 26 / target 34
  src/main/AndroidManifest.xml    # INTERNET, ACCESS_NETWORK_STATE, FINE/COARSE_LOCATION, GLES 3.0
  src/main/assets/map_style.json  # MapLibre-Style: projection globe, Esri Satellit + CARTO Labels, AWS Terrarium Terrain, Sky
  src/main/java/com/momro/weltentdecker/
    MainActivity.kt               # MapLibre.getInstance() + Compose-Theme
    ui/MapScreen.kt               # MapLibre MapView (Globus -> flache Karte) + Suche + Standort-Knopf + Dialoge
    ui/theme/Theme.kt             # freundliches Material-3-Farbschema
    data/NominatimRepository.kt   # Ortssuche via Nominatim (OpenStreetMap)
    data/LocationHelper.kt        # einmaliger Standort via LocationManager
```

## Lokal bauen

```bash
gradle wrapper --gradle-version 8.13  # optional: erzeugt gradlew + gradle-wrapper.jar zum Committen
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Hinweis: Ist `gradlew` nicht committet, erzeugen die CI-Workflows den Wrapper vor dem Build automatisch.

## CI: APK bauen

- **GitHub Actions**: `.github/workflows/build-apk.yaml` baut bei jedem Push auf
  `main`/`master` (und manuell via *Run workflow*) die APKs und lädt sie als Artifacts hoch.
  Bei Tags `v*` wird zusätzlich ein GitHub-Release erstellt.

## Signierung & Updates (wichtig)

Damit sich neue Versionen **ohne Deinstallieren** über die alte installieren lassen, muss jede
APK mit dem **gleichen Key** signiert sein. Debug-APKs aus der CI bekamen bisher von jedem
frischen Runner einen neuen Debug-Key (deshalb ging Updates nur nach Deinstallation).

Abhilfe: Die CI baut eine **signierte Release-APK** (`app-release.apk` im Release) mit einem
eigenen Keystore, das als GitHub-Secret hinterlegt ist. Einmalig anlegen (lokal mit JDK):

```bash
keytool -genkeypair -v -keystore welt-entdecker.p12 -storetype PKCS12 -alias weltentdecker \
  -keyalg RSA -keysize 2048 -validity 10000 -storepass MEIN_PASSWORT -keypass MEIN_PASSWORT \
  -dname "CN=Welt-Entdecker, OU=Apps, O=Momro, C=DE"
base64 -w0 welt-entdecker.p12 | gh secret set KEYSTORE_BASE64 --repo Momro/Osm-kids-map   # macOS: base64 -i
printf '%s' 'MEIN_PASSWORT' | gh secret set KEYSTORE_PASSWORD --repo Momro/Osm-kids-map
printf '%s' 'weltentdecker' | gh secret set KEY_ALIAS --repo Momro/Osm-kids-map
printf '%s' 'MEIN_PASSWORT' | gh secret set KEY_PASSWORD --repo Momro/Osm-kids-map
```

Solange das Secret fehlt, fällt die CI auf die Debug-APK zurück. **Hinweis:** Beim Wechsel von
einer alten Debug-APK (v1.3.0 und älter) auf die erste signierte Version muss die App **einmalig**
deinstalliert werden – danach funktionieren Updates ohne Deinstallation.

## Karten- & Suchdaten

- Karten-Engine: [MapLibre GL Native](https://github.com/maplibre/maplibre-native) (BSD-2-Clause, Open Source) – Android SDK `org.maplibre.gl:android-sdk-opengl:2026.11.2-globe` (Pre-Release mit Globe-Projektion; die stabile 13.x-Reihe kann auf Android noch keinen Globus rendern)
- Satellitenkacheln: [Esri](https://www.esri.com/) World Imagery (© Esri, Maxar, Earthstar Geographics, u. a.)
- Labels (Länder/Meere/Städte): [CARTO](https://carto.com/) Voyager only_labels (© [OpenStreetMap-Mitwirkende](https://www.openstreetmap.org/copyright) (ODbL), © CARTO)
- 3D-Gelände: AWS Terrain Tiles (Terrarium-Encoding, © OpenStreetMap-Mitwirkende, ODbL)
- Ortssuche: [Nominatim](https://nominatim.openstreetmap.org/) (nur bei Nutzereingabe, max. 1 Anfrage/s)
