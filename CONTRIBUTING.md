# Contributing to SensorLight

Contributions that improve gesture accuracy, reduce power usage, or fix device-specific quirks are very welcome.

## Guidelines

1. **Keep it lightweight:** Avoid adding heavy UI frameworks, analytics, background network polling, or unnecessary dependencies.
2. **Preserve permissions minimalism:** Do not add permissions (such as `CAMERA`) unless strictly required and clearly documented.
3. **Add unit tests:** Pure logic such as gesture detection (`ChopDetector`) and version comparison (`VersionComparator`) should include JVM unit tests under `app/src/test/`.
4. **Verify CI passes:** Pull requests run `testDebugUnitTest`, `lintDebug`, and `assembleDebug` via `.github/workflows/ci.yml`.
