# IngeLingo

Android aplikace pro přípravu na magisterskou zkoušku z německého jazyka (ČVUT FS, lekce 1–16 podle *DaF im Unternehmen A1/A2* + odborná technická lexika).

Podrobné zadání, struktura kurzu a technická architektura jsou popsány v [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md). Další návody:
- [docs/AI_LESSON_AUTHORING_GUIDE.md](docs/AI_LESSON_AUTHORING_GUIDE.md) – závazný manuál pro tvorbu obsahu lekcí L1–L16
- [docs/GOOGLE_FORM_GITHUB_BRIDGE.md](docs/GOOGLE_FORM_GITHUB_BRIDGE.md) – napojení zpětné vazby přes Google Formulář do GitHub Issues
- [tools/content-editor/README.md](tools/content-editor/README.md) – lokální PC webový editor obsahu a validátor

## Lokální sestavení a testy

- Vyžadováno JDK 25 a Android SDK (`compileSdk = 37`, `minSdk = 24`).
- Debug build (`cz.ingelingo.app.debug`) a Android unit testy:
  ```bash
  ./gradlew testDebugUnitTest assembleDebug
  ```
- Podepsaný release build (`cz.ingelingo.app`) vyžaduje lokální `keystore.properties` (není součástí Gitu) nebo proměnné prostředí `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`:
  ```bash
  ./gradlew assembleRelease
  ```
- Validace výukového obsahu a testy PC editoru (Python 3):
  ```bash
  python -m unittest discover -s tools/content-editor -p "test_*.py" -v
  ```

## PC editor obsahu

- Z kořenové složky projektu spusť **`.\editor`** (PowerShell), **`editor`** (CMD) nebo `tools/content-editor/start.bat` a otevře se webové rozhraní na `http://127.0.0.1:8765/` pro úpravy a validaci `catalog.json`, `lesson_XX.json`, `lexicon.json` i `answer_overrides.json`.

## Vydání nové verze (GitHub Releases)

- **Produkční Release (`cz.ingelingo.app`):** Workflow [release.yml](.github/workflows/release.yml) spustí unit testy, sestaví podepsané APK a vydá GitHub Release po nahrání tagu `v*` (např. `v0.7.0`).
- **Testovací Debug Pre-release (`cz.ingelingo.app.debug`):** Workflow [debug-release.yml](.github/workflows/debug-release.yml) sestaví perzistentně podepsané debug APK (paralelně instalovatelné s produkční verzí, s vlastním dev auto-updaterem) po nahrání tagu `dev-*` (např. `dev-0.7.0-dev.3`) nebo ručním spuštěním `workflow_dispatch`.

```bash
git tag -a v0.7.0 -m "Release v0.7.0"
git push origin v0.7.0
```

Pro fungování obou release workflow je nutné mít v repozitáři nastavené GitHub Secrets:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## 3D model hory

- Vlastní low-poly 3D model alpské hory vytvořený v Blenderu (`app/src/main/assets/models/ingelingo_mountain.blend` → `ingelingo_mountain.glb`), včetně tunelu, dřevěného mostu a okolních smrčků.

