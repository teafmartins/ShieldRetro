# ShieldRetro

ShieldRetro is an experimental ARM64 retro gaming platform for Android TV, initially targeting the NVIDIA Shield TV (2017). It runs as a regular Android application without root access, replacing neither the original firmware nor the Android TV launcher.

## Screenshots

![ShieldRetro Web Manager — Chuckie Egg](shieldRetro_example.png)

*ZX Spectrum gameplay running on NVIDIA Shield TV (2017), using the ShieldRetro web manager.*

## Current version: 0.2.42

- Android TV interface and foreground emulation service.
- Web manager for desktop and mobile browsers.
- Local multiplayer input with up to four controller slots.
- Touch controls, PC keyboard mapping, and browser gamepad support where available.
- Experimental Remote Play using JPEG frames, up to 10 fps, without remote audio.
- Persistent volume, JPEG quality and remote input settings.
- Automatic emulator selection for recognized Spectrum, Amiga, NES, SNES, Mega Drive, Game Boy and PlayStation formats.
- GitHub Actions downloads ARM64 Fuse, PUAE, Nestopia UE, Snes9x, Genesis Plus GX, mGBA PCSX ReARMed and experimental SwanStation cores and packages them in the APK.

The Java and native C++ build succeeded for an earlier prototype. The current version and bundled cores still require build and device validation. This is not yet a ready-to-play distribution.

## Build with GitHub Actions

Open [Actions](https://github.com/teafmartins/ShieldRetro/actions), select **Build Shield Retro APK**, and run the workflow on the main branch. Pushes to main or master also trigger builds.

After a successful run, download the **ShieldRetro-APK** artifact and extract ShieldRetro-debug.apk and SHA256SUMS.txt.

The workflow uses Java 17, Gradle 8.9, Android SDK 35, NDK 27.0.12077973 and CMake 3.22.1. It compiles Java and the native ARM64 library, packages emulator cores and runs Android lint. Emulator binaries are downloaded from the nightly Libretro buildbot; upstream versions are not yet pinned, so builds are not reproducible.

## Build locally

Install the same Java, Android SDK, NDK, CMake and Gradle versions listed above, plus Android Platform Tools (ADB). Run the following from the repository root in a Bash-compatible environment (with curl, unzip and readelf installed):

```bash
bash scripts/fetch-cores.sh
gradle :app:assembleDebug :app:lintDebug
```

The Gradle wrapper is not included. It can be generated with gradle wrapper --gradle-version 8.9. The APK is created at app/build/outputs/apk/debug/app-debug.apk.

## Install on NVIDIA Shield

Enable Developer Options and Network debugging on the Shield, then authorize your trusted computer when prompted. Install Android Platform Tools on the computer.

```powershell
adb connect 192.168.1.100:5555
adb -s 192.168.1.100:5555 install -r ShieldRetro-debug.apk
adb -s 192.168.1.100:5555 shell am start -n net.shieldretro/.MainActivity
```

Replace the example IP address with the Shield's actual IP address. Alternatively, use installer/Install.ps1 with -ShieldIP and -Apk. Its optional -CoreDirectory parameter installs trusted manual cores using run-as, which is available for debug builds. Disable network debugging after use.

Published CI APKs now require a permanent signing key. Pull requests build and lint but do not publish installable APKs. Local debug builds use a different key unless explicitly signed with the same permanent key. See [Signing setup](documentation/SIGNING.md). The first migration from an old debug key requires a one-time uninstall after backup; future upgrades with the same signing key preserve application data.

### Keep your library when updating

**Do not uninstall ShieldRetro to install a new version.** Install a new APK over the existing installation using `adb install -r` or the Windows installer. Always use APKs signed with the same permanent key. This preserves games, covers, BIOS, settings, token and app data. If Android rejects the update because of a signature mismatch, do not uninstall until you have backed up your data.

For an independent backup, select a writable shared folder outside `Android/data` (for example a USB drive or a shared Documents folder) or configure an S3-compatible bucket in the TV Settings. Selecting storage automatically restores missing files and backs up the local library. On startup, the app recovers missing files from the configured storage. Use **Back up library** in TV Settings or the web manager before uninstalling, and check that the operation completed without errors. After a reinstall, select the same folder or configure the same bucket again. Games, covers, BIOS ROMs, emulator and controller profiles, display and library UI preferences, volume, JPEG quality and remote input settings are supported. Access tokens, pairing sessions, cloud credentials, and emulator saves/save states are not included. No existing game files are overwritten by recovery.

## Games and emulator cores

| System | Core | Recognized extensions |
| --- | --- | --- |
| ZX Spectrum | Fuse | TAP, TZX, SNA, Z80, SZX |
| Commodore Amiga | PUAE | ADF, ADZ, LHA, HDF, IPF, DMS |
| Nintendo NES / Famicom | Nestopia UE | NES, FDS, UNF, UNIF |
| Super Nintendo / Super Famicom | Snes9x | SFC, SMC, FIG, SWC, BS |
| Sega Mega Drive / Master System / Game Gear | Genesis Plus GX | MD, GEN, SMD, SMS, GG, BIN (detected Sega header) |
| Game Boy Advance / Game Boy / Color | mGBA | GBA, GB, GBC |
| Sony PlayStation | PCSX ReARMed | CHD, PBP, ISO, IMG, CUE + BIN |

Recognized extensions determine the suggested emulator, not guaranteed compatibility. Unknown or ambiguous formats require manual selection. Games and proprietary BIOS files, including Amiga Kickstart ROMs, are not included. Import legally obtained files through the web manager (up to 256 MiB per file).

Manual ARM64 cores may be obtained from trusted sources such as https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/. Native cores execute with application privileges. Do not install untrusted libraries. Hardware-rendered OpenGL/Vulkan cores are not supported by this prototype. The frontend implements only part of the Libretro ABI; missing callbacks, BIOS files and options can prevent individual games from starting.

Before distributing APKs publicly, review each core's license and provide corresponding source and notices where required.

## Web manager

Open ShieldRetro on the television. The application displays its IP address and access token. Open http://SHIELD-IP:8080 on a PC or mobile device connected to the same trusted network, enter the token and connect. The TV displays the token in high-contrast text. On trusted personal browsers, leave Remember this trusted browser enabled to reconnect automatically on subsequent visits. Disconnect removes the saved token. The token is stored locally in the browser and remains an administrative credential; do not remember it on shared computers.

Import a game or BIOS, select a game and leave the emulator on Automatic for recognized formats. Press Play and check the status. Enable the remote gameplay preview to view the game in the browser.

## Technical details

- JNI / Libretro: dynamic core loading, basic callbacks, RGB565/XRGB8888/0RGB1555 framebuffer, local PCM audio, four joypad masks and a subset of physical keyboard input.
- HTTP web manager with token authentication; settings are stored persistently.
- Touch and PC keyboard input mapped to joypad controls, with browser gamepad support where permitted; four manually assigned, non-exclusive slots. Remote input expires after 750 ms.
- The foreground service can keep emulation running with the UI closed, but simultaneous use of other TV apps and suspend behavior remain untested.

## Security and limitations

HTTP does not encrypt the access token. Use only a trusted private network or VPN. Never expose the manager or ADB ports directly to the internet. A single administrative token is displayed on the TV; user roles, QR pairing and granular permissions are not yet implemented.

Remote input uses polling rather than WebSocket and may miss short presses. Some browsers restrict the Gamepad API on HTTP origins. Mouse input, native remote keyboard, overlays, save states, persistent SRAM, multi-disk handling, per-game options, native SMB/NFS clients, automatic metadata scraping, automatic core updates, H.264/WebRTC/Opus and save-state backups remain planned.

## Initial test checklist

1. Install the debug build and confirm Android TV is unchanged.
2. Open the LAN web manager and verify invalid and valid token handling.
3. Import a legally obtained game, launch it with the appropriate software core, and verify video, audio and Back navigation.
4. Test two physical controllers and a remote controller in slot 2; verify buttons are released after a connection loss.
5. Change volume and quality, restart the application and verify persistence.
6. Test Remote Play and returning to Home; check behavior and temperature. Do not assume compatibility with simultaneous TV applications.

See the [development roadmap](documentation/ROADMAP.md) and the [Libretro ABI reference](https://github.com/libretro/libretro-common/blob/master/include/libretro.h).

## Remote keyboard (v0.2.2)
Remote Play offers an emulated keyboard mode, a joypad shortcut mode and an on-screen keyboard with function keys, navigation keys and lockable modifiers. Remote key states expire after 750 ms without updates. The frontend clears input on focus loss and offers Release all keys. The native engine forwards keyboard polling and registered Libretro keyboard callbacks. Core-specific keyboard behavior and short key presses still require device testing; browser-reserved shortcuts and non-US keyboard layouts are not fully supported.

## Native core diagnostics (v0.2.3)
The frontend now provides the Libretro logging callback and records core initialization and game loading in Android logcat under ShieldRetroCore. This addresses a suspected missing logging callback during PUAE initialization on Shield TV. Device validation is required. Native crashes are not yet isolated in a separate process.

## Manager workspace (v0.2.4)
The desktop manager places connection, library and settings in a left sidebar and a large live preview with controller and keyboard on the right. Mobile layouts stack gameplay above options. Preview starts automatically after launch, and the game stage supports browser fullscreen where available. Connection and settings are collapsible. The signing workflow accepts a single-key PKCS#12 store without requiring a specific alias.

## Game gallery (v0.2.5)
The manager opens a searchable cover gallery with system filters. Selecting a game card launches it using automatic emulator selection and replaces the gallery with Remote Play. Back to library returns to browsing without stopping the game; Stop ends emulation. Add cover or Change cover uploads a JPEG, PNG or WebP image (maximum 5 MiB) to the Shield, where it is stored as a resized JPEG. Missing artwork uses local system-themed placeholders. No external cover scraping is included. Covers are included in the external files directory for backup and can be mirrored to independent storage.

## Physical keyboard mapping (v0.2.6)
Remote Play defaults to Hybrid mode: mapped physical keys act as a joypad, other keys use the emulated computer keyboard. The default joypad mapping is arrows for direction, Space for B/fire, Left Ctrl for A, Enter for Start and Right Shift for Select. Original computer keyboard mode forwards native cursor keys instead. Map keys assigns custom physical keys to joypad actions, saved per browser. Player 1 is the default remote slot. Key states are cleared on focus loss and short presses are extended to improve polling reliability. Browser-reserved shortcuts and core-specific joystick layouts still require device testing. Mouse pointer emulation is not included.

## Low-latency remote input (v0.2.7)
Keyboard and touch input changes now trigger immediate serialized HTTP requests, with a 16 ms input sampling interval and 250 ms idle heartbeat. Brief keyboard presses use a 45 ms minimum pulse. Remote preview polls every 40 ms (up to 25 fps), subject to encoding and network performance. Actual end-to-end latency requires testing on the Shield. This release does not include the planned Amiga compatibility overhaul.

## Game compatibility profiles (v0.2.8)
Game configuration saves per-game Libretro option overrides on the Shield. Run the intended core once, then Read core options to discover its advertised model, memory, firmware and other supported values. Unsupported overrides fall back to the core default and are recorded in diagnostics. The A500 starter profile requests puae_model=A500, subject to core validation. BIOS manager lists imported firmware names, sizes and MD5 hashes for comparison with the official core documentation; it does not supply ROMs or automatically certify compatibility. Core diagnostics displays recent core log messages. Mouse input, disk swapping, alternative PUAE core and native process isolation remain pending. Hardware validation is required.

## Kickstart ROM import (v0.2.9)
Open BIOS manager and choose Add Kickstart ROMs. Multiple files can be imported in one operation. Recognized unencrypted ROMs are identified by MD5 using the [PUAE firmware reference](https://docs.libretro.com/library/puae/#bios), saved under canonical filenames, and shown in the firmware inventory. Existing different files are never overwritten. Unrecognized files are rejected by automatic import; generic BIOS import remains available for encrypted ROMs and rom.key. No proprietary firmware is distributed. Relaunch the game after importing. Device testing is required.

## Spectrum keyboard controls (v0.2.10)
Spectrum games now default to Original computer keyboard mode, so Space, Enter and cursor keys reach the emulated machine when redefining game controls. A quick switch toggles keyboard and joystick modes. Both mode sends mapped keys to the joystick and original keyboard simultaneously. Keyboard mode and custom joystick bindings are saved per game in the current browser; Reset game keyboard settings restores defaults. The virtual keyboard always sends original keys regardless of physical keyboard mode. Hardware validation remains required.

## Advanced controller mapping (v0.2.11)
Controller Mapping stores a separate profile on the Shield for each game and player. Each of 16 logical controller inputs can send a Libretro joystick action, a computer key, both or neither. Profiles apply to Android controllers and the first browser gamepad (assigned to the selected remote player). D-pad and left analog stick share directional inputs; triggers are digital. Use Detect controllers and Identify next button (Shield capture requires a running game). Presets include default joystick, QAOP + Space, Sinclair keyboard 67890 and cursor keys + Space. Copy profiles between games and save changes without restarting the current game. Browser Gamepad API availability depends on the browser and secure-context restrictions. Core joystick type (e.g. Kempston) remains a separate core option. Right stick axes, arbitrary physical button discovery and multiple simultaneous browser gamepads are not yet supported. Hardware testing is required.



## Online imports and storage (v0.2.12)

- In the web manager, open **Import from URL**. Paste a direct HTTP(S) game/ZIP link or scan a normal HTML page. Select a discovered game link and optionally choose an image from the page or paste a direct cover URL. The filename override is useful for download endpoints without a game extension.
- **Download and import** saves the game; **Download and play** also starts the first imported game. The temporary destination uses the Shield application cache, is discarded when the service is recreated, and is not backed up. Permanent imports use the local library and are copied to the selected external destination, if configured.
- ZIP files are opened as data, and recognized game entries are extracted individually (no directory traversal, nested archive extraction or executable installation). Downloads and total extracted game data are capped at 256 MiB per archive, 1,000 entries, with a 2 MiB page scan and 5 MiB cover limit. Duplicate games are not overwritten. Multi-disk games remain individual files.
- Cover art is optional; use a local file, an image URL or a discovered image. No external database, copyrighted cover collection or game catalog is bundled. Scan supports static HTML links and image references, not arbitrary scripts, login flows or CAPTCHA.
- On the TV, choose **Choose library storage folder** to grant Android Storage Access Framework access to a writable folder on supported USB disks, SD cards or installed network/cloud document providers. Availability depends on the Shield firmware and installed document providers; direct SMB and NFS clients are not built in.
- For S3-compatible storage, select **Configure S3 library** on the TV. Enter an HTTPS endpoint without a path, bucket, region, access key, secret key and optional object prefix. The app uses path-style SigV4 requests; ensure the endpoint supports path-style access and conditional writes. The secret is encrypted with Android Keystore and never sent to the web manager. Use a dedicated least-privilege key with ListBucket scoped to the prefix and GetObject/PutObject on that prefix. AWS temporary session tokens are not supported. No bucket-wide public access is required.
- In the web manager, **Library storage → Refresh storage** copies new recognized games and ShieldRetro cover files from the configured folder or S3 prefix into the local library. **Back up library** copies missing games, covers and BIOS ROMs, and stores a versioned snapshot of supported settings and profiles. Existing objects are not deleted; existing games are not replaced. Cover updates explicitly replace the corresponding cover. **Use local storage only** disables external backing without deleting remote files. New permanent imports automatically copy to the configured destination.
- Storage is a local-cache-plus-backing-store model, not remote streaming: refresh currently downloads the entire set of missing recognized games, and requires sufficient local free space. Existing local files are skipped by filename, not compared by checksum. S3 is limited to 20 listing pages per refresh. Sync does not download ZIP archives from a storage folder; use URL import for archives. Save RAM and save states are not included in library backup.
- S3 public or presigned HTTPS download links and NAS-hosted HTTP(S) directories can also be used as import sources. HTTP imports are allowed for private LAN servers; prefer HTTPS and never expose the manager publicly. Only trusted administrators should provide URLs. Import uses no browser cookies or website credentials. Download only games and covers you are entitled to use.
- Nestopia UE is bundled by the core fetching script, with automatic NES/Famicom detection and the existing controller profiles. Famicom Disk System titles may require a legally supplied `disksys.rom` BIOS. Core availability, Android folder access, S3 interoperability and hardware gameplay must be verified with the APK.

### Test checklist

1. Import an authorized NES homebrew .nes file, then launch using Automatic. Check both players and controller mapping.
2. Scan a static directory page with relative ZIP, NES and cover links. Import a ZIP with two supported games; verify both are listed.
3. Test duplicate filenames, an unsupported ZIP, oversized files and invalid cover data. Existing games must remain intact.
4. Import temporarily; restart the service and verify the session game disappears.
5. Select a writable USB/SD folder, import a game and cover, back up existing files, then refresh with a new file in the folder.
6. Configure a test S3 bucket/prefix with scoped credentials; import/backup, verify objects and refresh from an empty local cache. Test wrong credentials, unavailable storage and an existing destination object.

## v0.2.13 — Storage permission lint fix

Require both read and write grants from the Android folder picker and pass the explicit supported permission constants to `takePersistableUriPermission`. This resolves the Android lint WrongConstant diagnostic without suppressing lint.

## v0.2.14 — Multi-select online imports

The web manager displays discovered download links in a searchable checklist. Paste a URL (supported browsers) or select Find games to scan. Use Select visible or Clear selection; existing filenames are marked In library. Import selected files sequentially with progress, per-file errors, and a final summary. Failed files remain selected for retry. A single selected file can use a filename override, cover URL or Download and play. ZIP contents are extracted during import, not during the link scan.

## v0.2.15 — Page metadata and local ZIP imports

The HTML scanner recognizes normal links with explicit download filenames or filename link text even when the URL lacks an extension. If no direct game links exist, it displays the page title and recognized filenames separately as metadata, not as downloadable files. JavaScript-driven or restricted websites still require a normal authorized browser download; scripts and gates are not bypassed. The local game upload now extracts ZIP archives using the same bounded archive importer as URL downloads.

## v0.2.16 — NES display aspect

NES games use a classic 4:3 presentation by default, with letterboxing or pillarboxing as needed instead of filling the display. Other systems retain their previous native framebuffer proportions in Automatic mode. The per-game Display aspect selector in the web manager also offers Square pixels (native framebuffer), Classic TV 4:3, and Original core aspect (Libretro geometry, when available). Changes take effect during gameplay on both TV and Remote Play. Pixel resampling is nearest-neighbor and size-limited. Hardware display testing is required.

## v0.2.17 — Browser pairing

Open the web manager and select **Pair with TV**. The browser displays a six-digit verification code; on the Shield main menu confirm that the code and requesting IP match, then select **Approve browser**. The admin token is returned only to the requesting browser via a short-lived, high-entropy, one-time pairing capability. Requests expire after two minutes; only one request can be pending at a time. Reject unrecognized requests. With **Remember this trusted browser** checked, the browser stores the token for automatic reconnect at the same origin (same IP/host and port). Disconnect forgets it on that browser. Manual token entry remains available. Pairing requires the television menu (stop a running game before approving) and does not provide TLS or separate per-browser permissions; use only a trusted LAN or VPN.

## v0.2.18 — Browser-assisted imports

The Import from URL panel offers Automatic Import and Browser-assisted Import. If a static page identifies a game but contains no direct download link, the manager switches to the assisted mode. Open the original page in a separate browser tab, use its normal authorized download process, then drop downloaded game or ZIP files onto the manager (or choose them with the file picker). Import multiple files sequentially, keep failures for retry, choose permanent library storage or temporary cache, and optionally associate an image found on the page with a single selected file. ZIP entries are extracted by the server; a single archive cover applies to its imported entries. The browser does not automatically access downloads or website cookies, execute a site's download forms or bypass its restrictions. Downloaded files are not automatically deleted from the browser device.

## v0.2.19 — SNES, system navigation and instant upload

Snes9x is fetched and packaged alongside the existing cores. SNES files are recognized by automatic core selection, ZIP extraction, URL scanning, storage sync, browser-assisted uploads and library filters. Automatic display mode uses 4:3 for NES and SNES. SNES keyboard defaults retain the arrows, Space/Ctrl and Start/Select mappings, with Z=B, X=A, A=Y, S=X, Q=L and W=R. The top bar displays locally styled system wordmarks (not official logo image files); click one to filter the library. Selecting a game, BIOS or Kickstart file now starts upload immediately. In browser-assisted mode, choosing or dropping files starts import automatically; select a cover first if importing one file. Failed assisted imports can still be retried. Automatic URL imports still require selection and confirmation. Core download, Android build and hardware validation remain required.

## v0.2.20 — System logo images

The header now includes four bundled SVG logo images instead of the previous text labels. They work offline and remain clickable library filters. The artwork is sourced from Wikimedia Commons, whose file pages identify these vector renditions as public-domain text logos; relevant trademarks remain the property of their respective owners. ShieldRetro is not affiliated with or endorsed by those companies.

- ZX Spectrum: https://commons.wikimedia.org/wiki/File:Sinclair_ZX_Spectrum-01.svg (Sinclair Research; vectorization by Dan Patrick)
- Amiga: https://commons.wikimedia.org/wiki/File:Commodore_Amiga_logo-12.svg (Commodore International; vectorization by Dan Patrick)
- NES: https://commons.wikimedia.org/wiki/File:NES_logo.svg (Nintendo; Commons vector rendition)
- SNES: https://commons.wikimedia.org/wiki/File:Super_Nintendo_Entertainment_System_logo.svg (Nintendo; vector recreation by Apollolux)

## v0.2.21 — Android TV game library

The native APK opens directly into a game library with a responsive, scrollable cover grid, game titles, system labels and filters for Spectrum, Amiga, NES and SNES. Missing covers display colored system placeholders; existing covers from the web manager are loaded asynchronously with a bounded bitmap cache. Use the TV remote D-pad or left analog stick to navigate, and OK or controller A to launch. Back stops emulation and returns to the library with the last selection. The Settings dialog keeps the web-manager address/token, emulator override, external folder, S3 configuration and external-library refresh. Browser pairing requests appear above the library when pending. The local library refreshes automatically while the menu is visible. Physical Shield TV layout and controller focus behavior must be validated on hardware.

## v0.2.22 — Mega Drive, Game Boy Advance and PlayStation

The three new ARM64 cores are packaged by the fetch script, with system filters in the TV and web libraries and bundled SVG system logos in the web header. Sega Master System/Game Gear and Game Boy/Game Boy Color are grouped with their corresponding core's library filter. Automatic mode uses 4:3 for Mega Drive and PS1; handheld systems keep the native framebuffer ratio. Keyboard presets include Z/X/A/S and Q/W for additional buttons. PS1 uses software graphics and digital controller input; analog controls, enhanced hardware rendering, disk swapping and reliable memory-card/save-state persistence are not yet implemented.

PlayStation: prefer CHD or PBP single-file content. For CUE/BIN import all flat track files together (ZIP or multiple assisted uploads), then launch the CUE file; BIN tracks may appear as Other in the library. CUE paths must be local basenames and tracks must exist in the same folder. Ambiguous BIN files are auto-detected as Mega Drive only when a Sega header is present; otherwise select the core explicitly. CUE, CHD, IMG and ISO default to PlayStation, not Sega CD. Use the existing BIOS upload for legally obtained scph5500.bin, scph5501.bin, scph5502.bin; mGBA BIOS is optional. No game or BIOS is bundled.

Game downloads, uploads and total ZIP extraction are now capped at 1 GiB, superseding the prior 256 MiB content limit. Cores that require a full in-memory ROM are still limited to 256 MiB to avoid excessive memory use. The three core download endpoints were checked, but APK and hardware validation remain required.

Core references and licenses: [Genesis Plus GX](https://docs.libretro.com/library/genesis_plus_gx/) (non-commercial core license), [mGBA](https://docs.libretro.com/library/mgba/) (MPLv2.0), [PCSX ReARMed](https://docs.libretro.com/library/pcsx_rearmed/) (GPLv2). Review core redistribution obligations before distributing builds.

Logo sources (Wikimedia Commons, trademarks remain with their owners): [Mega Drive](https://commons.wikimedia.org/wiki/File:MegaDriveJPLogo.svg), [Game Boy Advance](https://commons.wikimedia.org/wiki/File:Game_Boy_Advance_logo.svg), [PlayStation](https://commons.wikimedia.org/wiki/File:PlayStation_logo.svg).


## v0.2.24 — PlayStation compatibility and diagnostics

- PCSX ReARMed remains the automatic PS1 core. For a game that stalls, open **Game configuration → PS1 maximum compatibility → Save and play**. The profile requests interpreter mode, single-threaded GPU, automatic BIOS/region, no boot logo or frame skipping; it is slower and is not a guaranteed game fix. Core option values are matched case-insensitively when necessary.
- **Try SwanStation (software)** selects the experimental ARM64 alternative, constrained to software rendering because ShieldRetro does not implement a Libretro hardware graphics context. Alternatively select SwanStation from Emulator core. Use a valid PS1 BIOS. Device validation is required; graphics enhancement and hardware rendering are not implemented.
- BIOS manager has dedicated PS1 and GBA import controls. Known firmware is validated by MD5 and canonical filename; different installed files are preserved. The generic BIOS import remains available. No proprietary ROMs are included. A warning is displayed when launching PS1 without a verified BIOS.
- Direct keyboard PS1 controls: arrows, Enter (Start), Tab (Select), Z/Space (Cross), X (Circle), A (Square), S (Triangle), Q/W (L1/R1), 1/2 (L2/R2). Web and physical controller mappings remain available.
- Core diagnostics includes load stages, applied option values, step count, time since last completed step, input mask and native video callback counts. Copy the diagnostics while the game is stalled. Compare with a known-good legally obtained disc image; CHD verification is recommended for suspected damaged content.
- References: [PCSX ReARMed](https://docs.libretro.com/library/pcsx_rearmed/), [SwanStation](https://github.com/libretro/swanstation), [mGBA](https://docs.libretro.com/library/mgba/). Review core licenses before redistribution.


## v0.2.25 — Large URL import lists

The URL scanner now identifies up to 10,000 unique direct game/archive links per source page, replacing the former 200-link cap. It accepts HTML up to 8 MiB and retains up to 4 MiB of game link metadata for memory safety; the manager explicitly reports if the result list is truncated. The count excludes duplicate URLs. Source-site pagination and client-side JavaScript downloads are not automatically crawled or bypassed; scan individual pages as necessary.

The manager paginates results (50/100/200 per page), filters across the entire result set, supports selecting the current page or all matching results, and retains selections across pages and filters. Downloads stay sequential. **Stop after current file** lets the user pause a large batch without discarding completed imports or the outstanding selection. Only import content you have permission to use.


## v0.2.26 — IBM PC / MS-DOS (DOSBox Pure)

- Bundles the ARM64 DOSBox Pure Libretro core. IBM PC / MS-DOS is a TV and web library category, with a matching logo, cover placeholder, URL discovery and storage sync.
- Upload a ZIP containing DOS executables (.exe, .com or .bat); it is preserved as a single .dosz archive, including its original directory structure and data. For DOS archives that only contain disk images or have no executable, rename the ZIP to .dosz before upload. The original console ZIP extraction remains for other archives. The DOS archive import validates path traversal and declared expanded size (1 GiB). Direct .exe/.com/.bat, .ima and .vhd files are also recognized. Standalone executables often need their accompanying files; prefer DOSZ. ISO/IMG/CHD/CUE remain PS1 by default: explicitly select DOSBox Pure for PC disc images, or package them inside DOSZ.
- Game configuration → PC CPU and RAM → Apply PC profile → Save and play. Select Auto/386/486/Pentium and RAM (4–64 MB). The 486 option selects the instruction-set mode, not a real cycle-accurate 486 clock. Default core settings remain automatic unless a profile is selected. Further exposed DOSBox Pure options include CPU speed, sound and graphics, depending on the core build.
- Physical keyboard defaults to original computer keyboard in the web manager. Relative mouse deltas and three buttons are supported through the DOS trackpad (Player 1) and experimental locally connected mouse input on the Shield. Controller remapping remains supported; no dedicated gamepad-to-mouse mode is added.
- DOSBox Pure provides its own DOS environment. Windows 3.x/95 and installed OS disk images are experimental and require legally supplied OS media, additional setup, and testing. Neither games nor operating systems are bundled. DOSBox Pure save overlays are not included in the portable library backup yet.
- Reference: [DOSBox Pure](https://docs.libretro.com/library/dosbox_pure/), [source and license](https://github.com/schellingb/dosbox-pure). Android device and compatibility checks are still required.


## v0.2.27 — Focused web gameplay and navigation

- Browse game library, Import from URL, game configuration and controller mapping now switch between exclusive workspace panels. Closing URL import returns to the library without discarding search results and selections. In-progress imports may finish in the background without reopening the import panel or launching a game after the user navigates away.
- Play opens a focused workspace with the game title at the top, hides the library storage panel and system filter logos, and collapses the sidebar by default. Back to library does not stop the emulator; Stop does. Game options reopens the existing management sidebar when needed.
- Virtual controller, keyboard and DOS mouse controls are beside the gameplay on desktop, with automatic stacking for narrow/mobile screens. Fullscreen remains available.

## v0.2.28 — Mobile touch controls

- In Remote Play, choose Gamepad, Keyboard, Both or Mouse (DOS, Player 1). Touch controls support multiple simultaneous fingers and the game controller profile.
- Control settings include button size, landscape overlay opacity and optional vibration. Settings remain in the browser. Full screen includes the controls.
- On another paired phone, select **Join running game**, choose a player, and use **Controller only** to avoid streaming video while playing on the TV. No game restart is needed. Use separate player numbers for multiplayer games that support them.
- Virtual keyboard sends original emulated keys; tap modifiers to lock/unlock. Browser audio streaming remains unavailable.

## v0.2.29 — Gamepad shortcut on mobile

- A dedicated **Gamepad** button next to the game title stays accessible on small screens. Tap it to show the touch controller and bring it into view; tap again when the controller is visible to hide it.
- The mobile game screen displays the manager version next to the title. Portrait gameplay uses a more compact preview when the gamepad is active.

## v0.2.30 — Fixed mobile gamepad dock

- On a touch device, the gamepad now stays fixed to the bottom of the viewport when the Gamepad mode is selected, regardless of the preview size or scrolling.
- The Gamepad button is fixed at the top right on mobile. Open `http://SHIELD-IP:8080/touch` to explicitly force the touch layout if detection fails. This uses the same manager and pairing session.
- The server sends no-cache headers for both manager URLs so APK updates are not masked by a cached manager page.

### Native Android phone controls

On a touchscreen phone or tablet, the APK itself now shows a native Gamepad toolbar when playing locally, independently of the web manager. The virtual gamepad starts visible; Gamepad and Keyboard toggle the respective controls. The landscape layout overlays the controls, with one control type visible at a time; portrait can show both. Inputs use Player 1 and the configured game controller profile. Android TV remains full-screen without touch controls.

## v0.2.31 — Circular touch joystick and native mapping

- In the Android phone/tablet APK, a circular digital joystick is now the default. Drag in any direction, including diagonals, and release to return to neutral. It works simultaneously with the fire buttons.
- Use **Map** during the game to select the circular joystick or D-pad and assign each direction/button to a joystick action, keyboard key, both, or neither. Presets: Default joystick, QAOP + Space, Cursor keys + Space and Sinclair 67890. Save applies immediately.
- Direction style is stored per game on this device. The mapping is the same existing Player 1 profile shared by native, physical and browser controllers.

## v0.2.32 — Android icon, mobile lifecycle and landscape layout

- New adaptive launcher icon with an original shield/gamepad design.
- Locally launched phone games pause emulation and audio when the app is backgrounded, resume on return, and stop when the app is closed or removed from Recents. Android TV and web-launched game hosting behavior is unchanged.
- In landscape, controls occupy dedicated side panels: directional control and Select on the left, action buttons and Start on the right, and compact shoulder buttons above. The preview stays in its own center area with its original aspect ratio. Hiding the gamepad expands the image; the keyboard sits below it instead of covering it.

## v0.2.33 — S3 bucket name validation

- Accept uppercase letters in bucket names for compatible path-style S3 providers, preserving the exact name in requests. Provider-side naming restrictions still apply.
- Report invalid bucket names, invalid regions and missing access or secret keys separately. Saving settings does not test remote authentication; verify storage sync after saving.

## v0.2.34 — Native Android game imports

- On phones/tablets, the library now offers **Import files** (Android document picker, multiple selection, ROMs and ZIPs), **Import URL** (direct link or static page scan with searchable, multi-select results), and **Free games** (preset download sources).
- Presets: [David Hembrow's ZX Spectrum games](https://hembrow.eu/spectrum/), [AmigaPD](https://www.amigapd.com/top-100-pd-games-downloads.html) (public domain/shareware; optional charity donations), [nesdoug's free NES games](https://nesdoug.com/2018/09/05/downloads-free-games/), [NESdev 2020/21 competition](https://forums.nesdev.org/viewtopic.php?t=21635), and [µCity](https://codeberg.org/SkyLyrac/ucity/releases) (open-source Game Boy Color).
- Imports run in the background sequentially, use existing bounded file/ZIP validation and external backing storage, and display a per-batch summary. Games are not bundled. Only download content you have permission to use; author pages may change or require browser-assisted downloads. JavaScript/login forms are not bypassed. Native Android file picker, website compatibility and hardware testing are still required.

## v0.2.35 — Local-first import and S3 error diagnostics

- Save imported games locally before attempting external backup. Remote failures are reported as warnings; the local game is retained and a later Back up library can retry missing objects. Duplicate local files are still rejected, and conditional S3 writes are unchanged.
- S3 configuration now checks bucket listing with a read-only request before saving; successful listing does not prove write permissions. S3 errors include HTTP method and the provider error code, without logging credentials or raw response bodies.
- Native Settings includes Use local storage only, without deleting local or remote files. Backblaze needs a standard application key, not the master key. Provider compatibility and device validation are still required.

## v0.2.36 — Test bucket and remotely maintained game sources

- **Test bucket** in native S3 Settings uses the entered credentials without saving or changing them. It checks listing, uploads a tiny uniquely named test object, downloads it and compares its bytes, then attempts to delete only that object (specific version when supplied by the provider). Errors identify the failed stage; if deletion is forbidden, the app reports the remaining test object's name. No existing game or backup object is deleted or overwritten. A successful read does not imply deletion permission.
- **Free games** loads [game-sources.json](app/src/main/assets/game-sources.json) from this repository's main branch when opened, validates the JSON, and caches the last valid catalog. If the network fails, it uses the cache or the bundled copy. The list is searchable by platform or source. Remote changes need no APK update after v0.2.36; delivery may be briefly cached by GitHub.
- The shared page scanner supports public GitHub collection URLs of the form https://github.com/OWNER/REPOSITORY/tree/BRANCH via the Git Trees API, returning direct raw download links for recognized file types. Limits and ZIP checks still apply. The expanded catalog contains 19 source entries, including seven RetroBrews collections for supported systems. Some external pages require normal browser-assisted downloads; use Open in browser and then Import files. Licenses remain per game; only import content you have permission to use.
- To update Free games, edit the JSON file on GitHub (main branch), keeping `schema: 1` and the `sources` array. Each entry has `platform`, `name`, and an HTTPS `url`. Keep at most 200 entries and do not include commercial ROMs without distribution permission. The APK includes the same file as its initial offline catalog. Updates are picked up when Free games is reopened; no app update is needed.

## v0.2.42 — Quick gamepad-to-keyboard mapping

- Tap **Map** while playing on Android phone/tablet, tap a virtual gamepad button or direction, then choose a keyboard key. Each assignment is saved immediately per game, using the existing Player 1 controller profile and applying to native and compatible remote/physical controllers.
- Mapping mode temporarily shows individual D-pad directions even when the circular wheel is enabled. Mapped key labels appear on the buttons while mapping. Tap **Done** to return to play and restore the previous controls.
- By default a newly mapped button sends only the selected keyboard key; optionally enable **Also send joystick action**, or choose **Joystick only** to remove its key mapping. The old full mapping table and presets remain accessible through **Advanced** or a long press on **Map**.
- A connected controller's button or stick direction can also be selected during quick mapping on the phone/tablet. Television playback and web manager continue to use their existing controller profiles.

## v0.2.41 — Emulator information and local library storage

- Double-tap a system tab (or press OK/A twice on TV) to open an information dialog. Long-press or select the library game count as alternatives. All systems shows library totals.
- The web manager offers the same dialog on double-clicking platform logos or using Info beside the system filter.
- Shows installed cores, supported library formats, model/firmware and control guidance, local game counts, cover counts, game and cover bytes, temporary storage, largest game file, free device space and configured backup type.
- Storage figures describe local library files and associated artwork, not S3 bucket usage, BIOS, saves or emulator binary space. Multi-file games can count as multiple entries.

## v0.2.40 — ZX Spectrum 128K model selection

- Long-press a Spectrum game and choose **Spectrum model**, or use Settings → ZX Spectrum model per game. The web manager also includes a model dropdown in each Spectrum game's compatibility profile.
- Choose Automatic, Spectrum 48K, 128K, +2, +2A or +3. Settings persist per game in the existing profile and are passed to Fuse on the next launch. Other profile properties are preserved.
- Automatic mode recognizes 48K and 128K filename labels (including bracketed 128); otherwise it leaves the machine selection to Fuse. Manual model selection takes priority. The native library shows explicit/detected models.
- No new core is required for 128K. Spectrum Next is not included in this release.

## v0.2.39 — Delete and recover games from external storage

- Choose Device only or Device + storage; deleting from external storage requires a second confirmation. The device-only option ensures an external game copy exists before deleting locally, and preserves available artwork. If external deletion or backup fails, the local game is retained.
- Use the restore icon in the library or Settings → Recover a game from storage to list games missing on this device, including previously removed games, and recover the selected ROM and its cover. Successful recovery clears the local exclusion.
- External deletion applies to the selected game and its two known cover objects only. S3 version history/lifecycle rules may retain previous versions. Saved progress and other files are not deleted.

## v0.2.38 — Native library deletion and gameplay covers

- Use the library trash icon or long-press a game to delete its local file and cover after confirmation. Saves and external backups are retained; automatic recovery skips removed games until explicitly re-imported on this device.
- Games without a cover automatically capture a non-blank frame with visible image detail after six seconds (when one becomes available). The phone camera icon or TV keyboard F12 replaces the cover with the current emulator image, without controls or overlays.
- New covers are JPEG sidecars named `<game filename>.cover.jpg` beside the game. Permanent covers are also mirrored to configured external storage; older UUID-based covers remain readable.

## v0.2.37 — Backblaze B2 conditional PUT compatibility

- Backblaze regional S3 endpoints do not support the conditional PUT header used by ShieldRetro. For create-only writes, first request metadata for the exact object key (HEAD); proceed with an ordinary PUT only when the server returns 404. Any other error stops the write; already-existing objects are not intentionally replaced.
- Test bucket and normal game/backing uploads use the same compatible write path. Other S3 providers retain atomic `If-None-Match: *` writes. Existing explicit cover replacement behavior is unchanged.
- The Backblaze HEAD/PUT sequence is not an atomic create-only operation across multiple independent clients. Avoid concurrent uploads of the same key; B2 uses versioned buckets, subject to configured lifecycle retention. Real bucket/device testing remains required.
