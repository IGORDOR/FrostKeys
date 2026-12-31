# Material Keyboard

After each completed app change, publish an APK to IGORDOR/MaterialKeyboard on GitHub Releases without asking again unless the user specifies otherwise.

- Test the changes, increment versionCode, and match versionName to the new tag without the leading v.
- Push to main and run release.yml with the new tag. Mark debug builds as prereleases.
- Wait for GitHub Actions to finish, check that MaterialKeyboard.apk is attached, and compare its signing certificate with the previous release.
- Write release notes and upgrade instructions in English. Send the user links to the release and APK. If anything fails, report what remains unpublished.

From v1.9-rc.3 onward, use only the signing key pinned in scripts/verify-apk.sh. Never change the key or fingerprint to resolve access errors. Keep secrets private.

If Actions cannot access FROSTKEYS_SIGNING, build with assembleRelease. Pass the contents of /workspace/FrostKeys-signing/FROSTKEYS_SIGNING.txt as the FROSTKEYS_SIGNING environment variable only to scripts/sign-apk.sh with the output APK path. Run scripts/verify-apk.sh with the APK path and tag. Upload only the signed APK as a Git blob and pass its SHA as apk_blob when running release.yml.
