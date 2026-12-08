# Open NFC-UID

An open-source, 100% offline, rootless Android app for emulating ISO 14443-A (NFC-A) card UIDs on Android 15/16+ devices using standard Android NFC NCI APIs (`WRITE_SECURE_SETTINGS` via ADB or Shizuku — no root, no `INTERNET` permission, no native `.so` binaries).

---

## Verified Target Hardware & Stack

Tested on **Xiaomi 15 (`24129PN74G` / `dada_global`)**:
- **OS:** Android 16 (SDK 36, vendor SDK 35)
- **NFC Controller:** STMicroelectronics **ST54L** (`nfc_nci.st21nfc`, `st54l_fw.bin`, `/dev/st21nfc`)
- **Framework APIs confirmed available in `/system/framework/framework-nfc.jar`:**
  - `NfcAdapter.getNfcOemExtension()` (`pausePolling` / `resumePolling`)
  - `NfcAdapter.sendVendorNciMessage(...)`
  - `NfcAdapter.registerNfcVendorNciCallback(...)` / `unregisterNfcVendorNciCallback(...)`
  - *(Note: Pixel-specific `NfcOemExtension.emulateNfcTechnologyATag` is absent on Xiaomi HyperOS, so this project targets the raw NCI `CORE_GET_CONFIG` / `CORE_SET_CONFIG` path directly, with optional support for `emulateNfcTechnologyATag` on Pixels.)*

---

## How It Works (NCI 2.0 Flow)

1. **Permission setup (one-time):**
   Grant `android.permission.WRITE_SECURE_SETTINGS` via ADB:
   ```bash
   adb shell pm grant <package.name> android.permission.WRITE_SECURE_SETTINGS
   ```
   *(Optionally automate via Shizuku.)*
2. **Snapshot original NFCC config (read-only):**
   - Register a dynamic `Proxy` for `android.nfc.NfcAdapter$NfcVendorNciCallback`.
   - Send `CORE_GET_CONFIG` (`MT=1, GID=0x00, OID=0x03`) to read and persist the original values of:
     - `0x30` (`LA_BIT_FRAME_SDD`)
     - `0x31` (`LA_PLATFORM_CONFIG`)
     - `0x32` (`LA_SEL_INFO` — default `0x20` for ISO-DEP / HCE)
     - `0x33` (`LA_NFCID1` — default random `08:xx:xx:xx`)
     - `0x50` (`LF_PROTOCOL`), `0x53` (`LF_T3T_FLAGS2`), `0x58` (`LF_T3T_RD_ALLOWED`)
     - `0x85` (`NFCC_CONFIG_CONTROL`)
3. **Apply target UID:**
   - Pause NFC polling (`pausePolling`).
   - Send `CORE_SET_CONFIG` (`MT=1, GID=0x00, OID=0x02`) with:
     - `0x85 = 00` (`NFCC_CONFIG_CONTROL`)
     - `0x30 = 04`, `0x31 = 00`, `0x32 = 20` (keeps ISO-DEP / Google Pay HCE compatible)
     - `0x33 = <4, 7, or 10-byte UID>` (`LA_NFCID1`)
     - *(Optional)* Mute NFC-F / FeliCa (`0x50 = 00`, `0x53 = 00 00`, `0x58 = 40`) so multi-protocol readers don't prefer Type-F over Type-A.
   - Resume NFC polling (`resumePolling`).
   - Read back via `CORE_GET_CONFIG` to verify the controller retained `LA_NFCID1`.
4. **Restore defaults:**
   - Pause polling, write back the saved original snapshot via `CORE_SET_CONFIG`, resume polling, and verify exact restoration so Android's random UID privacy and Type-F/eSE behavior return to normal.

---

## Implementation Plan

### Phase 1 — Project Setup & Permissions
- Create a minimal Kotlin + Jetpack Compose Android project (`minSdk = 35`, `targetSdk = 36`).
- Declare only `android.permission.NFC` and `android.permission.WRITE_SECURE_SETTINGS` (strictly **no `INTERNET` permission**).
- Add a permission-check screen with one-tap copy of the `adb shell pm grant ...` command (and optional Shizuku integration later).

### Phase 2 — Reflection & Raw NCI Transport Layer
- Implement `NciTransport` wrapping reflection calls to:
  - `NfcAdapter.registerNfcVendorNciCallback` / `unregisterNfcVendorNciCallback`
  - `NfcAdapter.sendVendorNciMessage`
  - `NfcAdapter.getNfcOemExtension().pausePolling()` / `resumePolling()`
- Build clean NCI TLV encoders/decoders for `CORE_GET_CONFIG` (`GID=0x00, OID=0x03`) and `CORE_SET_CONFIG` (`GID=0x00, OID=0x02`) with response timeouts and error reporting.
- Add a **Read-Only Diagnostic Probe** button to verify `CORE_GET_CONFIG` support on any device before writing anything.

### Phase 3 — Safe Snapshot, Apply & Restore Engine
- Snapshot original parameters into local storage before the first write; refuse to write if snapshot is incomplete.
- Implement `applyUid(uid: ByteArray, muteTypeF: Boolean)` with post-resume readback verification.
- Implement `restoreOriginalConfig()` with readback verification and a `BOOT_COMPLETED` / app-startup recovery check if a previous session didn't restore cleanly.

### Phase 4 — Card Management & Quick UX
- Scan physical NFC-A cards via `NfcAdapter.enableReaderMode` (`tag.id`) + manual hex UID entry (4 / 7 / 10 bytes).
- Store saved cards locally (JSON / DataStore / Room).
- Add a Quick Settings `TileService` so you can toggle a card on right before tapping a door/elevator and immediately restore defaults afterward (keeping Google Pay random UIDs and FeliCa intact).

---

## Task List

- [ ] Initialize Gradle / Android Kotlin + Compose project (`minSdk 35`, `targetSdk 36`, no `INTERNET` permission)
- [ ] Implement `NfcReflector` for `NfcVendorNciCallback`, `sendVendorNciMessage`, and `pausePolling` / `resumePolling`
- [ ] Implement NCI TLV builder & parser (`CORE_GET_CONFIG` / `CORE_SET_CONFIG`)
- [ ] Build Read-Only Diagnostic Probe UI & verify on Xiaomi 15 (ST54L)
- [ ] Implement original config snapshot & safe restore (`restoreOriginalConfig`)
- [ ] Implement `applyUid` + optional Type-F mute + post-resume readback verification
- [ ] Implement NFC Reader Mode card scanner & local card list (add / rename / delete)
- [ ] Add Quick Settings `TileService` for fast activate / auto-restore
- [ ] *(Optional)* Add Shizuku support for on-device `WRITE_SECURE_SETTINGS` grant
- [ ] *(Optional)* Add `NfcOemExtension.emulateNfcTechnologyATag` backend for Pixel devices
- [ ] Add unit tests for NCI TLV encoding/decoding and UID validation (4 / 7 / 10 bytes)

---

## Limitations

- **UID-only:** Emulates Stage 1 ISO 14443-A anti-collision (`LA_NFCID1`). Does **not** emulate MIFARE Classic Crypto-1 sectors or encrypted transit cards.
- **Google Pay & Type-F:** While a custom UID is active, Type-A broadcasts the static UID instead of a random `08:xx:xx:xx` UID, and muting Type-F disables FeliCa until restored. Always restore defaults when done.
