# ColoriSense Android 1.5.2

## Current release

Android 8+ research app with Kotlin and Jetpack Compose. Records store experiment images, ROI measurements, metadata, OLS models and independent QC evidence. Current Room schema: 4. Snapshot schema: 4. Scientific method version: 2.

- Manual ellipse picker with resize, rotation and aligned magnifier.
- Ten image response features, shared fit interval, residual diagnostics and quantification gates.
- Experiment save/reopen, ZIP import/export, Excel/PDF and downloadable charts.
- Required operator for new saves. Compact profile cards show title, operator and save timestamp. Soft-delete, undo and restore retain evidence.
- Quadratic mode is explicitly a preview. Persistence, exported reports and unknown-sample quantification use OLS.
- Navy laboratory flask icon and matching Home branding.

Build with JDK 17 or newer (tested JDK 21), Android SDK 34 and the included Gradle 8.9 wrapper:

```powershell
./gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
```

Configure your local SDK location in untracked `local.properties` or `ANDROID_HOME`. Install APKs with `adb install -r`, then run the instrumentation command below. Use a dedicated test device. The four opt-in fixtures can create demonstration records or capture guide assets and are disabled in normal runs.

Latest button-focused run: 70 discovered, 66 passed, 4 opt-in fixtures skipped on Samsung SM-S908E / Android 15. Automated tests do not cover every external file provider, share destination or camera/device configuration. No independent chemical validation or certification is implied.

The sections below retain development history. Later release sections supersede earlier limitations.

Kotlin / Jetpack Compose app for image-based colorimetric analysis. Main flow: camera/gallery → manual ellipse ROI selection → concentrations → analysis → save or export.

## Saved analysis

New records retain the original bitmap as a lossless PNG in private files and a versioned JSON snapshot in Room: ROI geometry/rotation, concentrations, blank flags, per-ROI pixel statistics, all OLS regression points and coefficients, selected feature and blank policy. Opening a record restores the original results without recalculation. The Image & ROI tab shows the original image with the recorded sampling regions.

Database version 4 includes MIGRATION_1_2, MIGRATION_2_3 and MIGRATION_3_4; no destructive-migration fallback. Legacy coefficient-only records remain readable but cannot supply photos/data that were never stored. Images and records are app-private; export a ZIP before uninstalling/clearing app data.

## Export

- Excel: raw RGB, within-ROI SD/RSD, features, valid pixels, ROI geometry and regression summary.
- Full ZIP: original.png, analysis.json, samples.csv, regressions.csv and processing notes.
- PDF: selected OLS model summary; not a certified laboratory report.

RGB transforms are not measured UV–Vis spectra. LOD/LOQ are engine estimates and require independent validation. The quadratic chart mode is a preview; saved/exported models remain OLS. Calibration ZIP import is available. Legacy records cannot supply missing original measurements.

## Development

Verified with the local JDK 21, Gradle 8.9 and Android SDK 34 toolchain. Build assembleDebug and assembleDebugAndroidTest, install each APK with adb install -r, then run:

    adb shell am instrument -w -r com.colorisense.app.test/androidx.test.runner.AndroidJUnitRunner

Use a dedicated test device or back up app-private data before testing. Do not use Gradle connectedDebugAndroidTest on a user's device without checking teardown settings: its runner may uninstall the target app and erase local data. Direct instrumentation preserves the installed package. Current suite: 35 tests, including snapshot persistence, v1→v2 migration, UI save/reopen, exports, picker controls and rotated pixel sampling.

## 1.2 research review

Camera/gallery now share full-resolution EXIF normalization (all eight orientations). The former AE-lock label is replaced by centre focus, matching actual CameraX behavior. Gallery selection remains available without camera permission.

The Data Review tab adds non-mutating diagnostics, OLS residuals and in-fit RMSE. ZIP also exports residuals.csv and quality_review.txt plus export app version. Existing algorithm and model source files remain byte-identical. Tests cover real camera capture, EXIF, corrupt input, all result tabs, picker state restoration and PDF rendering in addition to persistence/export regressions. Software tests are not analytical-method validation. Unstored images are not restored after process death; saved records remain durable.

## 1.3 / scientific method v2

- ROI filtering never falls back to rejected/full-ROI pixels. Fewer than 8 valid pixels marks the sample invalid; means/SD are unavailable.
- Log RGB features use -log10(sample channel / mean valid blank channel), consistently across fitting and the optical tab. No blank means the log feature is unavailable. These remain image-derived signals, not wavelength-resolved absorbance.
- LOD/LOQ use 3.3/10 * sample SD of feature responses across >=3 valid blank ROIs / abs(slope). This minimum is an application guard, not a claim of independent replicates or completed validation. Zero blank variance, missing blanks or unusable slope produce unavailable limits. No synthetic sigma=1 or automatic residual-based fallback.
- Invalid fits carry a status; invalid coefficients are non-finite internally, JSON/Room use null, Excel uses N/A, CSV empty values and UI uses an em dash. Status and sigma source are exported. Constant response retains a horizontal OLS fit with undefined R² and inverse prediction.
- Snapshot schema 2 persists sampling status, fit status, sigma/source, blank count and method version. Schema 1 loads as legacy v1 with exact stored coefficients/points. Legacy optical transforms are not recomputed on opening.
- Quadratic previews now use centred/scaled x and QR, rejecting insufficient distinct levels. Saved calibration models remain OLS.
- Inactive prediction path no longer classifies food safety; v2 models only, no returned extrapolated concentration.

Functional and numerical tests do not replace validation with independently prepared standards, blanks and repeated measurements under controlled acquisition conditions.


## 1.4 / research workflow
- Home: import an app calibration ZIP (original.png + analysis.json). Restore exact recorded data into an unsaved session; explicitly Save to create a new local record. Import does not overwrite existing records. ZIP input limited to 100 MB uncompressed, JSON8 MB, image24 MP.
- Setup tab: operator, analyte, batch and experimental conditions, persisted in snapshot schema3. Older schemas1/2 remain readable. Units remain µM; convert before entry. Metadata appears in Excel and PDF (long PDF fields abbreviated; full strings in ZIP/Excel).
- Setup tab: one shared manually selected concentration interval, retaining all original samples. Blank references remain available; outside points are grey in the main chart and six-panel figure. Old method1 records are read-only for refitting. No automatic optimal-range search or per-channel interval selection.
- New G/B feature uses the ratio of ROI means through the existing engine.
- Setup tab: export a 2400×1900 PNG with R/G/B/RG/RB/GB panels, equations outside plots, shaded fit intervals, grey excluded points, zero omitted, and undistorted source crops. Source thumbnail row shows first20 nonblank ROIs; plots retain all nonblank responses.
- Unknown sample tab: choose an image and one ellipse, use the active selected model; require method2, finite R² and at least3 distinct calibration levels. Do not extrapolate or assign food-safety labels. Log responses reference the current calibration blank; laboratory validation of imaging conditions is still required. Export a measurement ZIP with image, ROI/statistics, estimate/status and calibration snapshot. Measurement ZIP is distinct from a calibration ZIP and cannot be imported as one.
- Testing uses assemble + install-r + direct instrumentation; never connectedDebugAndroidTest on a user phone. Software checks do not validate an analytical method. Device matrix, process-death draft recovery, camera exposure/WB lock, arbitrary units, replicate workflow and formal audit trail remain future work.


## 1.5 / independent check review and quantification gates
- Schema4 retains lab-entered mean-bias/RSD acceptance criteria and check records (expected and back-calculated diagnostic concentrations, feature response, model fingerprint, image/ROI evidence, independent-preparation attestation, timestamp). Older1/2/3 snapshots load unchanged with no inferred approval.
- New Independent Check tab: set positive finite criteria before adding checks; criteria lock after the first record. A new study explicitly resets only the current unsaved study; stored profiles are not overwritten. Minimum policy is3 distinct check levels with3 records per level; lab must select an appropriate design. Only current model/metadata fingerprints count. Stale checks remain visible/exportable but do not establish approval of changed models.
- Known independent check samples are acquired via Unknown Sample tab: select a separate image/ROI, enter the known concentration and identifier, attest independent preparation, then add. Reusing the same image+geometry is rejected; overlap with calibration ROIs in an identical image is rejected. This cannot prove chemical independence or prevent deliberate misrepresentation.
- Check statistics use sample SD of replicate predicted concentrations, between-sample RSD and signed mean relative bias; pixel SD is not used as replicate precision. Failed/out-of-range diagnostic estimates are retained rather than silently omitted.
- Quantification requires method2, finite fit,3 calibration levels, valid ordered LOD/LOQ with LOQ within the fitted range, accepted check data, and a result inside both the fitted and independently checked concentration spans and at/above LOQ. Check levels used for quantification must include3 levels at/above LOQ. Outside-fit estimates remain diagnostics only. Missing evidence files block reported quantification at the UI boundary. Existing coefficients and snapshots are retained; many existing profiles will now correctly show no eligible quantitative result until checks are provided.
- Calibration and measurement ZIP exports include check evidence images and review data. Calibration ZIP import restores check images under new private filenames without changing model fingerprints. Excel gains a check sheet when records exist; PDF explicitly states the quantitative-review status. Export does not constitute analytical-method validation or certification.
- Stored PNGs and user records are preserved through install-r. Independent real samples, matrix/selectivity, recovery, between-day robustness and device validation remain laboratory responsibilities. No claim of zero defects or universal analytical accuracy is made.


## 1.5.1 / saved profile management
- Home cards show operator name from recorded metadata; old profiles without a name show “Chưa ghi nhận”. Removed the generic image/ROI/data/chart caption.
- Operator is mandatory for new saves, enforced in both Save dialog and ViewModel. Existing records are not assigned invented names. Cancelling the Save dialog discards the draft operator entry.
- Trash icon requires confirmation. Soft deletion stores deletedAt and hides the record from the active list; it retains images/QC evidence and allows immediate Undo or later restore in “Hồ sơ đã xóa”. This is not permanent erasure. No background cleanup of trashed research evidence is performed.
- Room4 additive migration3→4 preserves prior columns and starts all existing rows active. Backup before upgrade retained. Tests use isolated records for delete/undo/restore; real user profiles are untouched.
