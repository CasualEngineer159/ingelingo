# IngeLingo – Lokální PC editor obsahu

Pomocný webový editor pro prohlížení, úpravu, vytváření a validaci veškerých výukových JSON dat aplikace ([app/src/main/assets/content](../../app/src/main/assets/content)). Běží čistě lokálně přes standardní Python 3 bez externích závislostí a do výsledného APK se nepřibaluje.

## Spuštění
- Z kořenové složky projektu stačí v terminálu zadat **`.\editor`** (PowerShell) nebo **`editor`** (CMD) – podporuje i volitelné argumenty jako `--port 8766` nebo `--no-browser`.
- Případně spusť dvojklikem **`start.bat`** (nebo `python tools/content-editor/server.py`).
- Otevře se prohlížeč na adrese `http://127.0.0.1:8765/`.

## Sekce editoru
1. **Katalog (`catalog.json`)** – přehled L1–L16, úprava názvů a podkapitol, přepínání `available`, založení kostry nové lekce `lesson_XX.json`.
2. **Lekce (`lesson_XX.json`)** – editor všech 12 typů kroků napříč vlajkami A–D, stanem E, údržbou i test-outem, včetně karet slovní zásoby (`vocabulary`) a gramatického přehledu (`grammar`), náhledu surového JSONu a TTS předčítání v prohlížeči.
3. **Lexikon (`lexicon.json`)** – vyhledávání, přidávání a úprava hesel, `surfaceForms` a progresivních morfologických řádků (`minLesson`).
4. **Odpovědi (`answer_overrides.json`)** – správa dodatečně schválených odpovědí podle `exerciseId` s živým testerem šablon `(a|b)` a `[volitelné]`.
5. **Validace & Testy** – živá kontrola chybějících tokenů v lexikonu (s přímým tlačítkem pro doplnění do lexikonu), duplicitních ID, dlaždic a rozpočtů kroků + spuštění ostrých unit testů `gradlew.bat testDebugUnitTest`.
