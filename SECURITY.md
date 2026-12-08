# Security Policy

## Reporting a Vulnerability

If you discover a security issue in SensorLight (for example, related to intent handling, `FileProvider` exposure, or update verification), please open a private security advisory on GitHub or contact the repository maintainers before disclosing it publicly.

## Release Integrity

- Official APKs are built in GitHub Actions from tagged commits (`v*`) and published alongside `SHA256SUMS.txt` on the Releases page.
- Verify the APK checksum before sideloading if you download outside the in-app updater.
