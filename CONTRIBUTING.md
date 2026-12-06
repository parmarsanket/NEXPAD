# Contributing to NEXPAD

Thank you for your interest in contributing to **NEXPAD**! Whether you are fixing a transport bug, refining a procedural vector control, improving accessibility, or sharpening documentation, your help is welcome.

Please also read our [Code of Conduct](./CODE_OF_CONDUCT.md) before participating.

---

## Ecosystem Overview

Before opening an issue or pull request, make sure you are targeting the right repository:

| Repository | Scope |
|---|---|
| **[NEXPAD](https://github.com/parmarsanket/NEXPAD)** *(this repo)* | Android client, Jetpack Compose procedural controls, HUD Studio, IMU/gyro fusion, USB AOA / Wi-Fi UDP / ADB / Bluetooth transports |
| **[NEXPAD-Desktop](https://github.com/parmarsanket/NEXPAD-Desktop)** | Windows companion server, ViGEmBus kernel controller emulation, WinUSB driver setup, DSU motion server |
| **[NEXPAD-Protocol](https://github.com/parmarsanket/NEXPAD-Protocol)** | Shared binary protocol specification and NXPRC layout runtime |

---

## Ways to Contribute

1. **Report bugs** using our [Bug Report template](./.github/ISSUE_TEMPLATE/bug_report.yml).
2. **Suggest improvements** using our [Feature Request template](./.github/ISSUE_TEMPLATE/feature_request.yml).
3. **Report accessibility barriers** described in [ACCESSIBILITY.md](./ACCESSIBILITY.md).
4. **Submit Pull Requests** for bug fixes, performance improvements, tests, or documentation updates.

> **Security vulnerabilities:** Please **do not** open a public issue. Follow [SECURITY.md](./SECURITY.md) instead.

---

## Development Setup

### Prerequisites
- **JDK:** **JDK 21** (Eclipse Temurin or Amazon Corretto)
- **Android SDK:** Android Studio with Build Tools `35.0.0`+ and recent Platform SDK
- **Git:** Standard CLI or Android Studio integration

### Local Build & Test Commands

```powershell
# 1. Clone and enter the repository
git clone https://github.com/parmarsanket/NEXPAD.git
cd NEXPAD

# 2. Verify Kotlin compilation
.\gradlew.bat compileDebugKotlin

# 3. Run unit tests
.\gradlew.bat testDebugUnitTest

# 4. Assemble Debug APK
.\gradlew.bat assembleDebug
```

---

## Non-Negotiable Engineering Standards

All code contributions must preserve the invariants documented in [AGENTS.md](./AGENTS.md):

1. **Zero Suppression Guarantee:** Strictly zero `@Suppress` or `@SuppressLint` annotations in Kotlin source files. Fix types, nullability, and lint warnings at the root instead of suppressing them.
2. **100% Procedural Vector Controls:** Gameplay buttons, triggers, D-Pads, and thumbsticks must be rendered procedurally via Jetpack Compose `Canvas` and `DrawScope` (never raster PNG/JPEG/WEBP button assets).
3. **Low-Latency 200 Hz Input Pipeline:** Do not add blocking calls, `Thread.sleep`, or unnecessary allocations inside high-frequency pointer callbacks or the 200 Hz (5 ms) UDP/AOA streaming loop.
4. **Zero Telemetry & Local-Only Guarantee:** Never add analytics, crash-reporting SDKs, ad libraries, or outbound internet connections. All communication stays local (USB, local LAN UDP, ADB reverse, or Bluetooth RFCOMM).
5. **Respect Existing Code & Comments:** Keep changes focused on the issue being solved and preserve unrelated documentation and comments.

---

## Pull Request Workflow

1. Fork the repository and create a descriptive branch from `main`:
   - `fix/<short-topic>` for bug fixes
   - `feat/<short-topic>` for enhancements
   - `docs/<short-topic>` for documentation improvements
2. Use Conventional Commits where practical (e.g., `fix(touch): ...`, `feat(hud): ...`, `docs: ...`).
3. Add or update unit tests covering your change and confirm these pass locally:
   - `.\gradlew.bat compileDebugKotlin`
   - `.\gradlew.bat testDebugUnitTest`
4. Open a Pull Request using our [Pull Request template](./.github/pull_request_template.md) and clearly describe what was tested (device model, Android version, and transport mode).

---

## Licensing

By contributing to NEXPAD, you agree that your contributions will be licensed under the **Apache License, Version 2.0**. See [LICENSE](./LICENSE) for details.
