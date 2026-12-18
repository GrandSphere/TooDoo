# TooDoo

TooDoo is yet another to-do app for Android. Nothing special about this one, just the way I like it. Share something into it and it becomes a to-do.

## License

TooDoo is licensed under the GNU General Public License v3.0 (GPL-3.0).

Copyright © 2025 Grand Sphere Studios

## Features

- Todos: A list of things to do, supports additional notes, pictures, and files.
- Share: Share from another app to TooDoo adds a to-do.
- Backup: Export and import a JSON backup or the full database.

## Technical Information

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose
- **Architecture**: MVVM
- **Database**: Room
- **Minimum SDK**: Android 8.0 (API 26)
- **Target SDK**: Android 15 (API 35)
- **Build**: Gradle 8.9, JDK 17

## Getting Started

### Prerequisites

- JDK 17
- Android SDK command-line tools (`cmdline-tools`, `platform-tools`, `emulator`, `platforms;android-35`, `build-tools`)
- `ANDROID_HOME` set, or `sdk.dir` in `local.properties`
- A device or emulator

### Build

1. Clone the repository:

   ```bash
   git clone https://github.com/GrandSphere/TooDoo.git
   cd TooDoo
   ```

2. Build the debug APK (use `gradlew.bat` on Windows):

   ```bash
   ./gradlew assembleDebug
   ```

   The APK is written to `app/build/outputs/apk/debug/TooDoo-(version)-debug.apk`.

   Release builds (`./gradlew assembleRelease`) require a `keystore.properties` file in the repository root.

### Debug on emulator

1. Install SDK packages:

   ```bash
   sdkmanager "platform-tools" "emulator" "platforms;android-35" "build-tools;35.0.0" "system-images;android-35;google_apis;arm64-v8a"
   ```

2. Create an AVD named `Pixel_10`. If the `pixel_10` hardware profile is missing, use another Pixel profile and keep the AVD name `Pixel_10`:

   ```bash
   avdmanager create avd -n Pixel_10 -d pixel_10 -k "system-images;android-35;google_apis;arm64-v8a"
   ```

3. Start the emulator:

   ```bash
   emulator -avd Pixel_10
   ```

4. Install the debug build:

   ```bash
   ./gradlew installDebug
   ```

## Known Issues

Report issues at https://github.com/GrandSphere/TooDoo/issues.
