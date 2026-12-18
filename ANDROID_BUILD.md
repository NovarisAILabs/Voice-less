# Android build and Maps configuration

## Continuous integration

The `Android build` GitHub Actions workflow runs for pull requests targeting `main` and pushes to the AURORA Maps feature branch. It uses JDK 21, Gradle 9.3.1, and Android SDK Platform 36.1, then assembles the debug APK and runs local unit tests. A successful run publishes the debug APK as a short-lived workflow artifact.

## Local build prerequisites

- JDK 21
- Gradle 9.3.1
- Android SDK Platform 36.1
- Android SDK Build Tools compatible with the Android Gradle Plugin

The repository's Gradle wrapper scripts are present, but the wrapper JAR is not checked in; use an installed Gradle 9.3.1 distribution unless the wrapper is restored.

## Optional environment values

The Secrets Gradle Plugin writes values from `.env` / `.env.example` directly into generated BuildConfig Java string fields. Keep optional empty values quoted exactly as shown in `.env.example` (for example, `CESIUM_ION_TOKEN=""`); unquoted empty assignments generate invalid Java and break the Android build. The root `.env` is ignored by Git and must never be committed.

## Google Sign-In configuration

Google Sign-In uses the OAuth **Web application** client ID. Set `GOOGLE_WEB_CLIENT_ID` in the ignored root `.env` file; do not commit the value. The Android app reads it through the Secrets Gradle Plugin. If the project includes a valid `google-services.json`, the Firebase-generated `default_web_client_id` resource remains a fallback. Without either configuration, Google sign-in is disabled with a clear message while guest access remains available.

## Maps configuration

- The 2D map uses MapLibre Native with the OpenFreeMap Liberty style, based on OpenStreetMap data. It does not require a Google Maps API key or Google Maps billing. The public style/tile service has its own fair-use policies and should be reviewed before high-volume production use.
- Cesium 3D can run with the OSM cartography fallback when `CESIUM_ION_TOKEN` is not configured.
- Cesium ion imagery, terrain, and 3D buildings require a public, read-only token with `assets:read` access to the assets used by AURORA. A token embedded in an APK is extractable, so it must not be treated as a private secret.
- Never commit the root `.env` file or signing keys. The CI workflow generates an ephemeral debug key for its build.
