# Permanent APK signing

Create a private signing key on a trusted computer with JDK 17 installed:

```powershell
keytool -genkeypair -v -keystore shieldretro-signing.p12 -storetype PKCS12 -alias shieldretro -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=ShieldRetro"
```

Choose a strong password when prompted. Keep the keystore and password backed up securely outside the repository. Never share them in chat or commit them.

Open https://github.com/teafmartins/ShieldRetro/settings/secrets/actions and add two repository secrets:

- SHIELDRETRO_KEYSTORE_BASE64: copy the encoded file using PowerShell:
  `[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\shieldretro-signing.p12).Path)) | Set-Clipboard`
- SHIELDRETRO_KEYSTORE_PASSWORD: the password chosen above.

Clear the clipboard after entering the encoded secret. Run Build Shield Retro APK manually on main. The workflow fails closed if signing credentials are missing, signs the debug APK with the permanent key, verifies the certificate and publishes the usual artifact. Pull requests never publish APKs or receive signing credentials. Protect branches and review workflow changes before merging; users with workflow write access can potentially access repository secrets.

Only if migrating from a different signing key, uninstall after backup. For normal upgrades never uninstall: use adb install -r. Before any unavoidable uninstall, use Settings → Back up library with independent shared storage (outside Android/data) or S3, verify success, stop the game and also back up the external games, BIOS and saves directories using ADB pull from /sdcard/Android/data/net.shieldretro/files/ if accessible. Also record settings as needed. The portable library backup excludes access tokens, S3 credentials, save RAM and save states; reselect the same external storage after reinstalling. Uninstall deletes app data including the token. Install the new signed APK once, then restore backed-up files via the manager or ADB if accessible. Future installs using the same key can use adb install -r without uninstalling. Never regenerate the signing key for routine builds.

A PKCS#12 file exported by Windows PowerShell is also supported, provided it contains exactly one private key and its certificate. The signing tool automatically selects that key; no fixed alias is required. Do not regenerate an existing key.
