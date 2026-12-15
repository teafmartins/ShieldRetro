# Roadmap to v1.0

English is the default language for the entire project: Android TV interface, web manager, mobile controls, error messages, documentation, code comments and release notes.

## P0 — Emulation and device validation

Complete cloud builds and NVIDIA Shield 2017 tests. Build a PUAE/Fuse/VICE compatibility matrix, support Libretro options, WHDLoad and BIOS handling, system-specific joystick ports, keyboard and mouse input, save states and SRAM. Add synthetic-core tests and per-game profiles.

## P1 — Library and administration

Add a SQLite catalog, system and extension detection, authorized metadata, USB Storage Access Framework integration, SMB with protected credentials, caching and bulk imports. Improve the English TV interface and web manager. Add temporary QR pairing tokens, administrator/player separation, rate limiting, profiles, controller mapping and parental controls.

## P2 — Remote Play

Replace polling with WebSocket or WebRTC DataChannel. Implement MediaCodec H.264, Opus, WebRTC signaling and browser playback with JPEG fallback. Validate hardware support and latency; target 720p60 at 5 Mbps initially. Add remote audio and headless gameplay on LAN and VPN. Headless mode must not be advertised as supported until tested.

## P3 — Distribution

Provide an installer with redistributable cores after reviewing their licenses, an authorized freeware catalog, signed updates, backup and recovery. Document automatic configuration and acceptance tests for each system.
