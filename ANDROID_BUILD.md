# Android build and Maps configuration

## Continuous integration

The Android build workflow assembles the debug APK and runs local unit tests. A successful run publishes a short-lived debug APK artifact.

## Optional environment values

The Secrets Gradle Plugin requires non-empty values to generate valid Java string fields. `.env.example` therefore uses `__AURORA_OPTIONAL_EMPTY__` for unset optional values. Runtime code treats this sentinel as unset. Replace it only in the ignored root `.env` file when configuring an optional integration; never commit real tokens or OAuth client IDs.

## Existing AI Studio sign-in

Preserve the Firebase and Google Sign-In configuration generated and managed by Google AI Studio. The app continues to use Firebase’s generated `default_web_client_id` resource as its fallback. Do not replace the project’s existing `google-services.json` or authentication setup. If neither an explicit Web client ID nor the Firebase resource is available, the existing guest-access fallback remains available.

## Maps configuration

- The 2D map uses MapLibre Native with the OpenFreeMap Liberty style, based on OpenStreetMap data. It does not require a Google Maps API key or Google Maps billing.
- Cesium 3D uses OSM cartography without an ion token. Cesium ion imagery, terrain, and 3D buildings require a public, read-only token with `assets:read` access.
- A token embedded in an APK is extractable; do not treat it as a private secret.
- Never commit the root `.env` file or signing keys.
