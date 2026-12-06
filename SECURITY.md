# Security Policy

## Supported Versions

Security fixes are provided for active production releases of **NEXPAD (Android)**:

| Version | Supported |
|---|---|
| `1.1.x` (Current development / store track) | :white_check_mark: Supported |
| `1.0.x` (Production release) | :white_check_mark: Supported |
| Pre-1.0 / older development snapshots | :x: Not supported |

---

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub issues, discussions, or pull requests.**

If you discover a vulnerability in NEXPAD, please report it privately using one of these methods:

1. **GitHub Private Vulnerability Reporting (Preferred):**
   Navigate to the repository's **Security** tab -> **Advisories** -> **Report a vulnerability** (`https://github.com/parmarsanket/NEXPAD/security/advisories/new`).
2. **Direct Maintainer Email:**
   Email **[parmarsanket265@gmail.com](mailto:parmarsanket265@gmail.com)** with the subject line `[SECURITY] NEXPAD: <short summary>`.

### What to Include in Your Report
- Affected component (e.g., UDP receiver/transmitter, USB AOA endpoint, ADB reverse bridge, Bluetooth RFCOMM handler, or `.nxlayout` / `.nxprc` file parser)
- Affected app version, Android OS version, and device model
- Clear reproduction steps or a minimal proof of concept
- Potential security impact and any suggested remediation

### Response Timeline
- **Acknowledgment:** Within **48 hours** of receipt
- **Initial triage & severity assessment:** Within **5 business days**
- **Coordinated disclosure:** We will coordinate fix verification and release notes with you before publishing an advisory

---

## Security Scope & Architecture Notes

- **Offline-First & Zero Telemetry:** NEXPAD makes no outbound internet connections, runs no analytics/ad SDKs, and requires no accounts or credentials. See [PRIVACY_POLICY.md](./PRIVACY_POLICY.md) for the full permission audit.
- **High-Priority Areas:**
  - Bounds checking and validation of incoming feedback/pairing packets (`GamepadFeedback`) over UDP, USB AOA, ADB, or Bluetooth RFCOMM
  - Safe parsing of user-imported custom HUD/button configuration files (`.nxlayout` / `.nxprc`)
  - Local network pairing authentication and unintended input injection protections
- **Companion Security Issues:** If your finding specifically affects Windows kernel driver handling, WinUSB elevation, firewall rules, or the desktop UDP/DSU receiver, please report it against **[NEXPAD-Desktop](https://github.com/parmarsanket/NEXPAD-Desktop)**.
