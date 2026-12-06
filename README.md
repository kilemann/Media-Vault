# Media Vault

Privat Android-app (Kotlin + Jetpack Compose) som samler alle bilder og videoer på telefonen: kamera, skjermbilder og bilder fra andre apper – også fra skjulte `.nomedia`-mapper.

## Installere
1. Åpne https://kilemann.github.io/Media-Vault/ på telefonen og trykk «Last ned APK» (eller hent `MediaVault.apk` under [Releases](https://github.com/kilemann/Media-Vault/releases)).
2. Åpne filen og tillat installasjon fra nettleseren/filbehandleren når Android spør.
3. Første gang: velg **Tillat alle** for bilder og video.
4. For skjulte mapper: trykk (i) → slå på «Ta med skjulte mapper» → gi «Tilgang til alle filer».

Nye versjoner installeres over den gamle (samme signatur).

## Bygging
GitHub Actions bygger APK ved hver push til `main` og lager en release når versjonen i `app/build.gradle.kts` (`appVersionName`) er ny. Husk `versionCode`, `package.json` (samme versjon – bygget stopper ellers) og `CHANGELOG.md`.

Nedlastingssiden (`index.html`) publiseres med GitHub Pages fra `main`.

Lokalt: åpne mappen i Android Studio, eller `./gradlew assembleRelease`.

### Signering
Som standard signeres med en fast debug-nøkkel i repoet (`app/debug.keystore`), slik at oppdateringer kan installeres over hverandre. For egen nøkkel: legg inn secrets `KEYSTORE_BASE64` (base64 av .jks), `KEYSTORE_PASSWORD` og eventuelt `KEY_ALIAS`. Merk: bytte av nøkkel krever én avinstallering.

## Krav
Android 13 (API 33) eller nyere. Laget for Pixel 10.
