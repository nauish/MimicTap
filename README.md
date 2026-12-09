# MimicTap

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
  - *(Note: `NfcOemExtension.emulateNfcTechnologyATag` is absent on Xiaomi HyperOS, so this project targets the raw NCI `CORE_GET_CONFIG` / `CORE_SET_CONFIG` path directly, with optional support for the Android NFC OEM API on supported devices.)*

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
     - `0x58` (`LI_A_RATS_TB1`), `0x85` (`NFCC_CONFIG_CONTROL`)
     - `0x50` (`LF_PROTOCOL`), `0x53` (`LF_T3T_FLAGS2`)
3. **Apply target UID:**
   - Pause NFC polling (`pausePolling`).
   - Send `CORE_SET_CONFIG` (`MT=1, GID=0x00, OID=0x02`) with:
     - `0x85 = 00` (`NFCC_CONFIG_CONTROL`)
     - `0x30 = 04`, `0x31 = 00`, `0x32 = 20`, `0x58 = 40` (`LI_A_RATS_TB1`, keeps ISO-DEP / Google Pay HCE compatible)
     - `0x33 = <4, 7, or 10-byte UID>` (`LA_NFCID1`)
     - *(Optional)* Mute NFC-F / FeliCa (`0x50 = 00`, `0x53 = 00 00`) separately and non-fatally so multi-protocol readers don't prefer Type-F over Type-A.
   - Resume NFC polling (`resumePolling`).
   - Read back via `CORE_GET_CONFIG` to verify the controller retained the Type-A profile (with retry, post-resume reapply, and automatic rollback on failure).
4. **Restore defaults:**
   - Pause polling, write back the saved original snapshot via `CORE_SET_CONFIG` (and restore Type-F if muted), resume polling, and verify restoration so Android's random UID privacy and Type-F/eSE behavior return to normal.

---

## Limitations

- **UID-only:** Emulates Stage 1 ISO 14443-A anti-collision (`LA_NFCID1`). Does **not** emulate MIFARE Classic Crypto-1 sectors or encrypted transit cards.
- **Static Type-A UID while active:** While a custom card is active, Type-A broadcasts that card's static UID instead of Android's random `08:xx:xx:xx` UID (ISO-DEP / Google Pay HCE stays compatible via `LA_SEL_INFO = 0x20`). Enable the built-in **Auto-Restore timer** or use the Quick Settings tile to return to random UIDs automatically.
- **Optional Type-F (FeliCa) muting:** FeliCa is unaffected by default. Type-F is only temporarily muted if you explicitly enable the per-card **Mute NFC-F (FeliCa)** switch, and returns to normal once defaults are restored.
