## Summary

<!-- Describe what this pull request changes and why. -->

## Related Issue

<!-- Link related issue(s), e.g., Closes #12 -->

## Type of Change

- [ ] Bug fix (non-breaking change addressing an issue)
- [ ] New feature / enhancement (non-breaking change adding functionality)
- [ ] Performance / latency / allocation optimization
- [ ] Accessibility / ergonomics improvement
- [ ] Documentation update
- [ ] Build / tooling / test update

## Testing & Environment

- **Device & Android OS tested on:** <!-- e.g., Pixel 8 / Android 15 (or JVM unit tests only) -->
- **Transport tested (if applicable):** <!-- USB AOA 2.0 / Wi-Fi UDP / ADB Reverse / Bluetooth / N/A -->
- **NEXPAD Desktop version (if applicable):** <!-- e.g., 1.0.5.0 / N/A -->

## Engineering Checklist

- [ ] `.\gradlew.bat compileDebugKotlin` passes cleanly
- [ ] `.\gradlew.bat testDebugUnitTest` passes with zero skipped/failing tests
- [ ] Zero `@Suppress` or `@SuppressLint` annotations introduced ([AGENTS.md](../AGENTS.md))
- [ ] Gameplay controls remain 100% procedural Compose `Canvas` vectors (no raster button assets)
- [ ] High-frequency 200 Hz input & touch paths avoid blocking calls and per-frame allocations
- [ ] Offline-first / zero-telemetry invariants preserved (no analytics, ads, or outbound calls)
- [ ] Relevant documentation (`README.md`, `ARCHITECTURE.md`, `ACCESSIBILITY.md`) updated if needed
