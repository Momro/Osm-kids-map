# Welt-Entdecker (World Explorer)

**Summary:** Welt-Entdecker is a free, open-source Android app that gives children a Google-Earth-like experience on **one single, seamless map engine**: you start on a freely rotatable 3D globe and zoom smoothly into bright, high-resolution satellite imagery with country, sea and city labels plus 3D terrain. No login, no ads, no tracking, no street-level views. The app itself is licensed under the **GNU GPL v3.0** (see [LICENSE](LICENSE)).

## Features

- **One map engine, like Google Earth**: [MapLibre GL Native](https://maplibre.org/) (Android SDK, OpenGL ES) with a native `"projection": { "type": "globe" }` in the map style. The app starts on a real, freely rotatable **3D globe** and transitions **seamlessly, with no fade tricks**, into the flat detail map as you zoom in (MapLibre internally switches from globe to Mercator between zoom 11 and 12)
- **Bright satellite basemap**: **Esri World Imagery** (raster tiles) as the main layer – the globe looks light and colourful, and up close you get high-resolution aerial imagery (**no streets**)
- **Kid-friendly hybrid labels**: on top sits the raster layer **CARTO Voyager only_labels**, so countries, seas and cities stay readable at every zoom level
- **3D terrain**: free **AWS Terrarium** elevation tiles (`encoding: "terrarium"`, exaggeration 1.5) – mountains look plastic and tangible up close
- **Atmosphere**: a `sky` block in the style (blue sky, white horizon, zoom-dependent `atmosphere-blend`) plus a dark-blue background layer, so outer space is not just black
- **Great touch controls**: rotate / pinch-zoom / two-finger tilt gestures enabled, `maxPitch` 85, built-in compass for re-aligning; no custom overlays block the gestures
- Big, simple buttons: **+ / −** (zoom) and **“Where am I?”** (location is only shown locally on the map)
- Place search (Nominatim/OpenStreetMap)
- Colourful markers for found places (a “You are here!” dot for your own location), info window on marker tap
- Info dialog with privacy notes and a **version display** (to check the installed version)

## Privacy

- **No data is collected** – no login, no ads, no analytics.
- `INTERNET` is only used for map tiles (Esri World Imagery, CARTO labels, AWS Terrarium terrain) and the Nominatim place search.
- Location (`ACCESS_FINE/COARSE_LOCATION`) is only shown locally on the map on button press – never stored or transmitted.
- MapLibre's tile cache lives in the app's private storage, so **no storage permission** is needed.

## Project structure

```
.github/workflows/build-apk.yaml   # GitHub Actions: builds app-debug.apk on push to main/master
app/
  build.gradle.kts                # AGP 8.9.3, compileSdk 35, Kotlin 2.0.21, Compose BOM 2024.06.00, MapLibre android-sdk-opengl 2026.11.2-globe, minSdk 26 / target 34
  src/main/AndroidManifest.xml    # INTERNET, ACCESS_NETWORK_STATE, FINE/COARSE_LOCATION, GLES 3.0
  src/main/assets/map_style.json  # MapLibre style: projection globe, Esri satellite + CARTO labels, AWS Terrarium terrain, sky
  src/main/java/com/momro/weltentdecker/
    MainActivity.kt               # MapLibre.getInstance() + Compose theme
    ui/MapScreen.kt               # MapLibre MapView (globe -> flat map) + search + location button + dialogs
    ui/theme/Theme.kt             # friendly Material 3 colour scheme
    data/NominatimRepository.kt   # place search via Nominatim (OpenStreetMap)
    data/LocationHelper.kt        # one-shot location via LocationManager
```

## Build locally

```bash
gradle wrapper --gradle-version 8.13  # optional: creates gradlew + gradle-wrapper.jar to commit
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Note: if `gradlew` is not committed, the CI workflows generate the wrapper before building.

## CI: build the APK

- **GitHub Actions**: `.github/workflows/build-apk.yaml` builds the APKs on every push to
  `main`/`master` (and manually via *Run workflow*) and uploads them as artifacts.
  On `v*` tags a GitHub release is created as well.

## Signing & updates (important)

So that new versions install **without uninstalling** the old one, every APK must be signed
with the **same key**. Debug APKs from CI previously got a fresh debug key from every new
runner (which is why updates only worked after uninstalling).

Fix: the CI builds a **signed release APK** (`app-release.apk` in the release) with its own
keystore stored as a GitHub secret. Create it once (locally, with a JDK):

```bash
keytool -genkeypair -v -keystore welt-entdecker.p12 -storetype PKCS12 -alias weltentdecker \
  -keyalg RSA -keysize 2048 -validity 10000 -storepass MY_PASSWORD -keypass MY_PASSWORD \
  -dname "CN=Welt-Entdecker, OU=Apps, O=Momro, C=DE"
base64 -w0 welt-entdecker.p12 | gh secret set KEYSTORE_BASE64 --repo Momro/Osm-kids-map   # macOS: base64 -i
printf '%s' 'MY_PASSWORD' | gh secret set KEYSTORE_PASSWORD --repo Momro/Osm-kids-map
printf '%s' 'weltentdecker' | gh secret set KEY_ALIAS --repo Momro/Osm-kids-map
printf '%s' 'MY_PASSWORD' | gh secret set KEY_PASSWORD --repo Momro/Osm-kids-map
```

While the secret is missing, CI falls back to the debug APK. **Note:** when switching from an
old debug APK (v1.3.0 and older) to the first signed version, the app must be uninstalled
**once** – after that, updates work without uninstalling.

## Map & search data

- Map engine: [MapLibre GL Native](https://github.com/maplibre/maplibre-native) (BSD-2-Clause, open source) – Android SDK `org.maplibre.gl:android-sdk-opengl:2026.11.2-globe` (pre-release with globe projection; the stable 13.x line cannot render a globe on Android yet)
- Satellite tiles: [Esri](https://www.esri.com/) World Imagery (© Esri, Maxar, Earthstar Geographics, and others)
- Labels (countries/seas/cities): [CARTO](https://carto.com/) Voyager only_labels (© [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (ODbL), © CARTO)
- 3D terrain: AWS Terrain Tiles (Terrarium encoding, © OpenStreetMap contributors, ODbL)
- Place search: [Nominatim](https://nominatim.openstreetmap.org/) (only on user input, max. 1 request/s)

## License

This project is licensed under the **GNU General Public License v3.0** – see [LICENSE](LICENSE).
The map engine (MapLibre GL Native) is BSD-2-Clause licensed and compatible with the GPL.
Map and terrain data remain under their respective owners' terms listed above; they are
fetched at runtime and are not part of this repository.
