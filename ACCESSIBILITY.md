# Accessibility Statement for NEXPAD

## Our Commitment

**NEXPAD** is committed to making PC and emulator gaming more accessible on Android devices by letting players tailor touch controls, layout geometry, visual feedback, and motion input to match their physical comfort and ergonomics.

---

## Built-In Accessibility & Ergonomic Features

- **Flexible HUD Studio Layout Customization:**
  Every button, trigger slider, D-Pad, and analog thumbstick can be repositioned, resized (**50% to 200% scale**), and tuned for transparency (**10% to 100% opacity**) so players can build larger tap targets, one-handed layouts, or asymmetric grips.
- **Optional Motion Controls (No Hardware Gatekeeping):**
  Gyroscope steering and 6-axis motion aiming (`accelerometer` / `gyroscope`) are declared with `required="false"` and can be toggled off completely. All core gameplay remains playable via standard touch controls without needing wrist tilt or motion gestures.
- **Multi-Sensory Feedback (Tactile + Visual):**
  Game rumble events drive device haptics alongside subtle on-screen visual feedback, helping players confirm control actuation without relying solely on audio or touch precision.
- **Zero Raster Clutter & Contrast Options:**
  100% procedural Compose vector graphics stay razor-sharp across high-DPI magnification levels and screen sizes from phones to large tablets, with customizable themes and high-contrast visual accents.
- **System Screen Reader Support (Menus & Settings):**
  Setup screens, connection diagnostics, and configuration views use standard Jetpack Compose Material 3 semantics for TalkBack compatibility.

---

## Supported Environments

- **Operating System:** Android 8.0+ (targeted for modern Android APIs with Jetpack Compose Material 3)
- **Form Factors:** Android smartphones, foldables, and tablets (landscape orientation supported across varied aspect ratios)
- **Assistive Technology:** Android **TalkBack**, system font scaling, and display size scaling in setup/configuration flows

---

## Known Limitations

- **Active Gameplay Surface vs. TalkBack:** During live controller gameplay (`VirtualControllerScreen`), low-latency `<1 ms` multi-touch pointer processing intercepts simultaneous multi-finger touches directly, which conflicts with TalkBack's single-finger explore-by-touch gesture model while a game controller overlay is active. Switching back to setup/HUD Studio screens restores standard accessibility navigation.
- **Non-Standard Custom Button Visuals:** Some experimental procedural button styles prioritize aesthetic depth; selecting higher-contrast presets or larger HUD scales (`125%`–`200%`) improves legibility.

---

## Feedback & Reporting Accessibility Barriers

If you encounter an accessibility barrier, unreadable contrast, missing content description, or ergonomic limitation in NEXPAD, please let us know so we can prioritize fixing it:

- **GitHub Issues:** Open an issue in [NEXPAD Issues](https://github.com/parmarsanket/NEXPAD/issues/new/choose) (using the Feature Request or Bug Report template and mentioning accessibility).
- **Direct Email:** Contact **[parmarsanket265@gmail.com](mailto:parmarsanket265@gmail.com)** with details of your Android version, assistive technology (e.g., TalkBack version), and the screen or control affected.
