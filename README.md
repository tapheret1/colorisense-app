<p align="center">
  <img src="docs/assets/logo.png" width="96" height="96" alt="ColoriSense logo">
</p>

# ColoriSense

An Android app for **image-based colorimetric analysis and experimental data management** in laboratory research.

## Features

- Elliptical region selection, RGB statistics and color ratios.
- Linear calibration with selectable concentration ranges and residual analysis.
- Independent quality checks and concentration estimates when validation criteria are met.
- Experiment records with images, measurements and operator details.
- Excel, PDF, ZIP and chart exports; ZIP import and record recovery.

## Download

[Download the APK](https://github.com/tapheret1/ColoriSense_Android/releases/tag/v1.5.2). Requires **Android 8.0+**. The current release is a debug build for research testing.

Control imaging conditions and validate the analytical method with independent standards. Quadratic fitting is a preview; saved models and concentration estimates use linear OLS.

## Build

Requires JDK 17+, Android SDK 34 and the included Gradle wrapper.

```sh
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat`. Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Copyright

Copyright © 2026 Phạm Tiến Phát. All rights reserved.

Third-party components retain their respective licenses.
