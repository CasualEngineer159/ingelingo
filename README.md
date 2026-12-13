# IngeLingo

Android aplikace pro přípravu na magisterskou zkoušku z německého jazyka (ČVUT FS, lekce 1–16 podle *DaF im Unternehmen A1/A2* + odborná technická lexika).

Podrobné zadání, struktura kurzu a technická architektura jsou popsány v [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md).

## Lokální sestavení

- Vyžadováno JDK 25 a Android SDK (`compileSdk = 37`, `minSdk = 24`).
- Debug build a unit testy:
  ```bash
  ./gradlew testDebugUnitTest assembleDebug
  ```
- Podepsaný release build vyžaduje lokální `keystore.properties` (není součástí Gitu) nebo proměnné prostředí `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`:
  ```bash
  ./gradlew assembleRelease
  ```

## Vydání nové verze (GitHub Releases)

Workflow [release.yml](.github/workflows/release.yml) automaticky sestaví podepsané APK a vytvoří GitHub Release po nahrání git tagu ve tvaru `v*` (např. `v0.1.0`):

```bash
git tag v0.1.0
git push origin v0.1.0
```

Pro fungování release workflow je nutné mít v repozitáři nastavené GitHub Secrets:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## 3D model hory

- Vlastní low-poly 3D model alpské hory vytvořený v Blenderu (`app/src/main/assets/models/ingelingo_mountain.blend` → `ingelingo_mountain.glb`), včetně tunelu, dřevěného mostu a okolních smrčků.

