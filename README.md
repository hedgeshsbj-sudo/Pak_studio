# PAK STUDIO

Native Android application for inspecting local archive and configuration files.

## Current features
- Dark crimson tablet-friendly interface
- Open files through Android Storage Access Framework
- Preliminary Unreal PAK magic-byte detection (`E1 12 6F 5A`)
- HEX preview of the first 256 bytes
- Text editor for CFG, INI, JSON, LUA, TXT and XML with Save As
- Reads locally; files are not uploaded

## Build
GitHub Actions builds a debug APK on every relevant push or manual workflow dispatch.

Open **Actions → Android APK → Run workflow**, or wait for the push build to finish. Download the `pak-studio-debug-apk` artifact from the completed run and extract `app-debug.apk`.

## Limitations
The current PAK inspection is a signature check only. It is not a complete Unreal PAK parser or extractor and does not bypass encryption, signatures, integrity checks, or game protections. Large files are currently read up to the first 8 MiB for safe preview.
