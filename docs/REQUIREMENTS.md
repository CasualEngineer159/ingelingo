# IngeLingo – Projektové požadavky

Tento dokument shrnuje produktovou vizi, funkční i technické požadavky a plán realizace mobilní aplikace **IngeLingo** vzešlé z analýzy výukových podkladů, zkušeností studentů u zkoušky a úvodní specifikace (`/grill-me`).

---

## 1. Účel a cíl projektu

**IngeLingo** je nativní Android aplikace inspirovaná Duolingem, navržená na míru pro přípravu studentů strojní fakulty ČVUT na magisterskou zkoušku z německého jazyka (podle učebnic *DaF im Unternehmen A1* a *A2*, lekce 1–16).

- **Hlavní cíl:** Systematické osvojení německé gramatiky a jádrové slovní zásoby v kontextu reálných pracovních i běžných situací z učebnic a komplexní příprava na všechny části zkoušky (gramatika, čtení s porozuměním, poslech, sloh, ústní část včetně odborné technické lexiky).
- **Co aplikace není:** Nejde o pouhé mechanické memorování všech ~2 000 slovíček z učebnic. Slovní zásoba je vybírána účelně tak, aby podporovala komunikaci a gramatické jevy zkoušené u testu.
- **Cílová skupina:** Autor projektu a okruh spolužáků (cca do 20 uživatelů).

---

## 2. Analýza zkoušky (dle reportů z fóra Strojař, stav 2026)

Struktura a zaměření aplikace vychází ze zkušeností studentů se zkouškou u hlavních zkoušejících (Laurich, Kommová, Vítková):

1. **Písemná gramatika (nejvyšší bodová váha):**
   - Minulé časy: **Präteritum** a **Perfekt** (zejména silná a smíšená slovesa – viz seznam `Silná slovesa.pdf`).
   - Skloňování přídavných jmen (po určitém, neurčitém, záporném a přivlastňovacím členu i bez členu) a tvary členů a zájmen ve 3. a 4. pádě (Dativ / Akkusativ).
   - Zvratná slovesa a zvratná zájmena (`Reflexivpronomen`).
   - Rozkazovací způsob (`Imperativ` – formální i neformální).
   - Spojky a slovosled ve vedlejších větách (`weil`, `da`, `wenn`, `dass`, `als`, nepřímé otázky).
   - Předložky: časové, místní, směrové (`in`, `nach`, `zu`, `von`, `über`, `hinaus`/`raus`...) a předložky se 3. a 4. pádem (`Wechselpräpositionen`).
   - Časové údaje a tvorba názvů obyvatel / příslušníků zemí.
2. **Čtení s porozuměním:**
   - Delší „odborný“ nebo firemní text + 5 otázek s porozuměním.
   - Doplňování nabízených slov do textu.
   - Časové řazení vět za sebou a spojování začátků a konců vět.
3. **Sloh (typicky 2 krátké texty po cca 20–40 slovech, dříve 1 delší ~100 slov):**
   - Opakující se zadání: SMS z dovolené nebo služební cesty, pozvánka na oslavu/párty, odpověď na pozvánku, e-mail rodičům o studiu, zpráva z letní brigády, zážitek z výletu/dovolené (*Mein letzter Ausflug* / *Mein letzter Sommer*).
   - Velmi přísné hodnocení chyb (chyba ve větě = ztráta bodu).
4. **Ústní část:**
   - Krátký rozhovor (odkud student je, co je v jeho městě zajímavého, bydlení, volný čas, studium, práce, konverzační otázky typu *Sprechen A2*).
   - Reakce na situace nebo popisy z učebnice (např. role-play, popis částí firmy).
   - Překlad vybraných odborných a technických slovíček (geometrie, matematické operace, nářadí, automobil, počítač).

---

## 3. Zdrojové podklady, autorská práva a obsahová pipeline

### 3.1 Lokální zdroje (`.src-de/`)
Všechny podklady jsou uloženy lokálně ve složce `.src-de/`, která **zůstává v `.gitignore` a nesmí se nikdy dostat do Gitu ani do výsledného APK**:
- `Daf_im_Unternehmen_A1.pdf` (239 stran, sken bez textové vrstvy, lekce 1–10)
- `Daf-im-Unternehmen-A2.pdf` (244 stran, sken bez textové vrstvy, lekce 11–20; pro kurz se využívají lekce 11–16)
- `A1 Wortschatz L 1 - 10 N - Č.pdf` (slovníček A1 s textovou vrstvou)
- `A2 Wortschatz L 11 - 20 N-Č.pdf` (slovníček A2 s textovou vrstvou)
- `Silná slovesa.pdf` (seznam silných a smíšených sloves – ~70 položek: infinitiv, 2. os. j. č. přít. času, préteritum, příčestí minulé + pomocné sloveso `sein`, český překlad)

### 3.2 Veřejný repozitář a autorská práva
- GitHub repozitář projektu bude **veřejný** (nutné mimo jiné pro anonymní kontrolu nových verzí přes GitHub Releases API z aplikace).
- Obsah učebnic *DaF im Unternehmen* (Ernst Klett Sprachen) je chráněn autorským právem. Jednotlivá slovíčka a gramatická pravidla jako fakta lze použít, ale do repozitáře se **nesmí ukládat skeny ani doslovně přepsané texty a cvičení z učebnic**.
- Veškeré cvičební věty, dialogy, čtecí texty, vzorové slohy a česká gramatická vysvětlení budou **autorské (nové věty a parafráze)**.

### 3.3 Tvorba a distribuce obsahu
- Obsah lekcí generuje AI při vývoji postupně lekci po lekci (od Lekce 1 dále), autor obsah namátkově kontroluje.
- Výsledný obsah je uložen jako strukturované **JSON soubory v repozitáři** (`app/src/main/assets/...`) a přibalen přímo do APK – aplikace funguje **100% offline** bez vlastního backendu.
- Nové lekce a aktualizace obsahu se k uživatelům dostávají společně s novou verzí APK.

---

## 4. Struktura kurzu (Lekce 1–16 + Odborná lexika)

Kurz kopíruje dělení učebnic na **16 hlavních lekcí** (L1–L10 úroveň A1, L11–L16 úroveň A2). Každá lekce je rozdělena do **5 podkapitol A–E** přesně podle učebnice (*E = Schlusspunkt*, tedy souhrn a opakování lekce). V každé podkapitole jsou organicky propojena klíčová slovíčka a gramatika patřící k dané komunikační situaci (styl Duolingo).

### 4.1 Přehled lekcí 1–16

| Lekce | Podkapitoly A–E (témata dle učebnice) | Hlavní slovní zásoba | Klíčová gramatika |
|---|---|---|---|
| **L1** | A: *Herzlich willkommen!*<br>B: *Guten Tag, das ist …*<br>C: *Kommen Sie aus …?*<br>D: *Mein Name ist …*<br>E: *Schlusspunkt* | Země, kontinenty, abeceda, povolání, čísla 1–10, vizitka, instrukční fráze | Oznamovací věty, W-otázky, zjišťovací otázky (`Ja-/Nein-Fragen`), časování prvních sloves v prézentu (`ich, du, er/sie, Sie`) |
| **L2** | A: *Neu in der Firma*<br>B: *Im Personalbüro*<br>C: *Das Team*<br>D: *Arbeiten hier und dort*<br>E: *Schlusspunkt* | Oddělení a funkce ve firmě, čísla 11–bilion, země, státní příslušnost a jazyky, procenta | Určitý člen v nominativu, tvorba množného čísla, složená jména (`Komposita`), časování sloves v prézentu, osobní zájmena v nom., inverze podmětu |
| **L3** | A: *Arbeitsalltag*<br>B: *Ich habe ein Problem*<br>C: *Alles neu im Büro*<br>D: *Viele Grüße aus …*<br>E: *Schlusspunkt* | Kancelářský nábytek a potřeby, technika, barvy, informace o firmě, e-mail | Rozdíl mezi určitým a neurčitým členem, časování `haben` v prézentu, předmět ve 4. pádě (`Akkusativ`), nulový člen, tázací slovo `Welch-?` v nom. |
| **L4** | A: *Termine wann und wo?*<br>B: *Hast du Zeit?*<br>C: *Arbeit und Urlaub*<br>D: *Ich grüße dich!*<br>E: *Schlusspunkt* | Hodiny (oficiální/neoficiální), denní doby, dny v týdnu, měsíce, roční období, řadové číslovky, letopočty | Zápor pomocí `nicht` a `kein-`, časové předložky (`am, im, um, bis, von…bis, vom…bis, vor, nach`), osobní zájmena v akuzativu, spojky `aber, denn, und, oder` |
| **L5** | A: *Das Werk*<br>B: *Die Werksbesichtigung*<br>C: *Die Firmenstruktur*<br>D: *Wie war die Besichtigung?*<br>E: *Schlusspunkt* | Úseky a oddělení závodu, prohlídka podniku, bezpečnost, média a e-mail, hodnocení | Modální slovesa v prézentu (`dürfen, können, müssen, wollen, möchte-`), větný rámec (`Satzklammer`), místní a časové údaje s `in` a `an`, préteritum `haben` a `sein` |
| **L6** | A: *Ein Arbeitsessen*<br>B: *Ein bisschen Small Talk*<br>C: *Ich nehme …*<br>D: *Wir möchten zahlen!*<br>E: *Schlusspunkt* | Jídla a nápoje, objednávání a placení v restauraci, počasí, rodina, koníčky | Přivlastňovací členy (`Possessivartikel`) v nom. a akuzativu, modální sloveso `mögen`, slovesa se změnou kmenové samohlásky v prézentu |
| **L7** | A: *Wo finde ich Sie?*<br>B: *Wenden Sie bitte!*<br>C: *Ziehen Sie um mit …*<br>D: *Besuch mich mal!*<br>E: *Schlusspunkt* | Popis cesty a orientace, dopravní prostředky, stěhování a balení | Slovesa s odlučitelnou předponou v prézentu, věty s modálními a odlučitelnými slovesy, formální a neformální `Imperativ` (sg./pl.), místní předložky |
| **L8** | A: *Einladung zum Firmenjubiläum*<br>B: *Nur noch 14 Tage!*<br>C: *Das Fest*<br>D: *Sommer-Small-Talk*<br>E: *Schlusspunkt* | Strojírenství, konstrukce a výroba, plánování firemní oslavy, letní dovolená | Časové předložky `ab`, `seit`, návrhy (`Sollen wir…?`, `Wollen wir…?`), modální sloveso `sollen`, **Perfekt** (pravidelná i nepravidelná slovesa se `sein`, větný rámec) |
| **L9** | A: *Der erste Tag bei Holzer*<br>B: *Was hast du denn gemacht?*<br>C: *Am Computer arbeiten*<br>D: *Beim Trainee-Stammtisch*<br>E: *Schlusspunkt* | Oddělení a úkoly ve firmě, vyúčtování cestovních nákladů, příkazy a práce na počítači | **Perfekt** (slovesa s `haben`, slovesa s odlučitelnou a neodlučitelnou předponou), ukazovací zájmena `dies-` a `der/das/die` v nom./akk., `Welch-?` |
| **L10** | A: *Eine Dienstreise*<br>B: *Wetter und Kleider*<br>C: *Die Niederlassung*<br>D: *Frühstück international*<br>E: *Schlusspunkt* | Spoje a cestování, předpověď počasí, oblečení, vývoj a obrat firmy, snídaně | Konstrukce `nicht / kein- …, sondern`, **modální slovesa v préteritu** |
| **L11** | A: *Feier mit Kollegen*<br>B: *Was schenken wir?*<br>C: *Alles gut geplant?*<br>D: *Alles Gute für die Zukunft!*<br>E: *Schlusspunkt* | Rozlučková oslava, dárky, catering, jídlo a nápoje, blahopřání | Osobní zájmena v dativu, předmět ve 3. pádě (`Dativ`), slovosled ve větách s akuzativem a dativem, slovesa pojící se s dativem |
| **L12** | A: *Die neue Wohnung*<br>B: *Wohin stellst du …?*<br>C: *Wo steht …?*<br>D: *So wohne ich*<br>E: *Schlusspunkt* | Byt, vybavení, nábytek, nájem, lokalita a infrastruktura | Skloňování přídavných jmen před podstatným jménem bez členu, **Wechselpräpositionen** (akkusativ vs. dativ), dvojice sloves `stellen/stehen`, `legen/liegen`, `setzen/sitzen`, `hängen`, `stecken` v prézentu a perfektu |
| **L13** | A: *Eine Ausbildung zu …*<br>B: *Eine Erfolgsgeschichte*<br>C: *Wie kam das?*<br>D: *Eine Firmenpräsentation*<br>E: *Schlusspunkt* | Vyučení a duální vzdělávání, strojírenství, historie a rozvoj firmy, rodina | `n-Deklination`, **Präteritum** pravidelných, nepravidelných a smíšených sloves |
| **L14** | A: *Home-Office, aber wie?*<br>B: *Wählen Sie bitte die …*<br>C: *Installation leicht?*<br>D: *Endlich arbeitsfähig*<br>E: *Schlusspunkt* | IT příslušenství, stížnosti a reklamace, telefonování a hotline, návody | Slovosled ve vedlejších větách (`Nebensätze`), příčinné věty s `weil` a `da`, podmínkové věty s `wenn`, vedlejší věty s `dass` |
| **L15** | A: *Dienstleistungen*<br>B: *Unser Auftrag für Sie!*<br>C: *Bitte trennen Sie …*<br>D: *Ihr Gebäude – wir managen es!*<br>E: *Schlusspunkt* | Správa budov, úklidové služby, třídění odpadu, časové pořadí činností | Zvratná zájmena a zvratná slovesa, **skloňování přídavných jmen** po neurčitém, záporném, přivlastňovacím i určitém členu |
| **L16** | A: *Auf Geschäftsreise*<br>B: *Auf dem Weg nach Hamburg*<br>C: *Unterwegs in der Stadt*<br>D: *An der Hotelrezeption*<br>E: *Schlusspunkt* | Vybavení hotelu, rezervace pokoje, letiště, cestování, památky, reklamace v hotelu | Nepřímé tázací věty, časové vedlejší věty s `wenn` (přítomnost/budoucnost/minulost) a `als`, vyjadřování směru (`hinaus`/`raus`…) |

### 4.2 Samostatná větev „Odborná lexika“
Mimo lekce 1–16 bude v aplikaci samostatná sekce **Odborná lexika**, zaměřená na slovní zásobu často zkoušenou u ústní části:
- **Kategorie:** Geometrie (útvary, tělesa, rozměry), Matematické operace (sčítání, odčítání, násobení, dělení, zlomky), Nářadí a dílna, Automobil a doprava (volant, řidič, spolujezdec, části vozu), Stroje a materiály, Počítač a kancelářská technika (obrazovka, klávesnice apod.).
- Výchozí sadu pojmů sestaví AI; datová struktura umožní snadnou náhradu či doplnění, pokud uživatel později dodá oficiální fakultní seznam (např. *odborná lexika 1x2.pdf*).

---

## 5. Typy cvičení a pravidla vyhodnocování

### 5.1 Podporované typy cvičení (9 typů)
1. **Výběr z možností (Multiple Choice):** výběr správného slova, slovesného tvaru, koncovky, předložky nebo členu (`der`/`die`/`das`).
2. **Doplňování do věty psaním:** doplnění správného tvaru slova, koncovky přídavného jména, zájmena, předložky nebo časovaného slovesa přímo do věty.
3. **Sestavení věty z dlaždic:** poskládání slov ve správném slovosledu (včetně větného rámce a vedlejších vět).
4. **Překlad CZ → DE a DE → CZ:** pomocí dlaždic nebo psaním na klávesnici; každá úloha podporuje seznam více přijatelných správných variant.
5. **Přiřazování dvojic (Matching):** spojování slovíček s překladem nebo spojování začátků a konců vět (formát známý ze zkoušky).
6. **Převod času:** přepis věty nebo slovesa z prézentu do perfekta nebo préterita.
7. **Čtení s porozuměním:** krátký souvislý text + otázky k porozumění, doplňování slov z nabídky do textu a chronologické řazení vět.
8. **Poslech (TTS):** vestavěný německý Text-to-Speech (`de-DE`) přečte větu či slovíčko (včetně tlačítka pro zpomalené přehrání) a uživatel ji napíše nebo vybere z možností.
9. **Mluvení (STT):** rozpoznání německé řeči (`SpeechRecognizer` v `de-DE`) a vyhodnocení shody s cílovou větou. Součástí obrazovky je vždy tlačítko *„Teď nemohu mluvit“* pro dočasné přeskočení mluvících úloh.

### 5.2 Přísná kontrola psaných odpovědí (jako u zkoušky)
- Vyhodnocení odpovídá přísnosti zkoušky: **chybná koncovka, špatný člen nebo malé písmeno na začátku německého podstatného jména se počítá jako chyba**.
- Tolerují se pouze přebytečné bílé znaky (mezery navíc na začátku/konci/mezi slovy) a volitelná interpunkce na konci věty (`.`, `?`, `!`).
- **Přehlásky a ostré s:** pokud uživatel napíše `ae`, `oe`, `ue`, `ss` místo `ä`, `ö`, `ü`, `ß` a zbytek odpovědi je zcela správně, odpověď se vyhodnotí jako **„Skoro správně“** s upozorněním na správný pravopis přehlásky / `ß`.
- **Rychlá lišta znaků:** při každém textovém zadávání se nad klávesnicí zobrazuje lišta s tlačítky pro vložení `ä`, `ö`, `ü`, `ß` (příp. `Ä`, `Ö`, `Ü`).
- **Zpětná vazba:** po vyhodnocení (zejména při chybě) se zobrazí krátké české vysvětlení příslušného gramatického pravidla a přímý odkaz do Přehledu gramatiky.

---

## 6. Doplňkové režimy a příprava na sloh / ústní zkoušku

1. **Opakování chyb (SRS):**
   - Každá úloha, ve které uživatel udělal chybu, se zařadí do fronty pro rozložené opakování (*spaced repetition*), aby se problémové jevy pravidelně vracely.
2. **Dril silných sloves:**
   - Samostatný procvičovací režim vycházející ze seznamu `Silná slovesa.pdf`: trénink trojic/čtveřic (*infinitiv → 2. os. j. č. přít. času → préteritum → příčestí minulé + pomocné sloveso `haben`/`sein`*).
   - Slovesa se odemykají postupně podle dokončených lekcí (s možností procvičovat i všechna již odemčená najednou).
3. **Přehled gramatiky:**
   - Přehledně strukturované české tabulky a stručná vysvětlení gramatiky (členěné po lekcích L1–L16 i podle gramatických témat), dostupné kdykoliv offline.
4. **Slovník:**
   - Prohledávatelný DE ↔ CZ slovník pokrývající slovíčka z lekcí L1–L16 a Odbornou lexiku, včetně rodu (`der`/`die`/`das`), tvaru množného čísla, příslušnosti k lekci a tlačítka pro přehrání výslovnosti (TTS).
5. **Příprava na sloh a ústní část:**
   - **Offline základ:**
     - Vzorové slohy a kostry/fráze pro typická zadání (SMS z dovolené/služební cesty, pozvánka, odpověď na pozvánku, e-mail rodičům o studiu, zpráva z brigády, výlet).
     - Řízené skládání slohu po větách a kontrolní seznam před odevzdáním (délka 20–40 slov, oslovení, pozdrav, slovosled po spojkách, minulý čas).
     - Kartičky s konverzačními otázkami k ústní zkoušce (témata z fóra i ze *Sprechen A2*) se vzorovými odpověďmi a slovíčkovými tipy.
   - **Volitelné AI hodnocení (Gemini API):**
     - Možnost nechat si opravit vlastní napsaný sloh nebo si vyzkoušet simulovaný ústní rozhovor přes Gemini API.
     - Využívá **vlastní API klíč uživatele**, který si každý uživatel zadá v Nastavení aplikace (klíč je uložen výhradně lokálně v zabezpečeném úložišti telefonu; nikdy není součástí APK ani zdrojového kódu). Bez klíče je tato funkce skrytá/neaktivní a vše ostatní funguje plně offline.

---

## 7. Gamifikace, postup a UI/UX

- **Lehká gamifikace:**
  - Získávání **XP** za dokončené podkapitoly a procvičování, sledování **denní série (streak)** a nastavitelný **denní cíl**.
  - **Bez životů (srdíček):** chyby učení neblokují a nenutí uživatele čekat.
- **Průchod kurzem:**
  - Lekce (1–16) a jejich podkapitoly (A–E) se odemykají postupně.
  - Každou lekci je možné **přeskočit rozřazovacím testem** (*test-out*), pokud danou látku uživatel již ovládá.
- **Jazyk a vzhled:**
  - Uživatelské rozhraní kompletně v češtině, studovaný jazyk němčina.
  - **Material 3** (Jetpack Compose), podpora **světlého i tmavého režimu** (výchozí podle systému + ruční přepínač v Nastavení).
  - Jemné zvukové efekty a haptická odezva při odpovědích (obojí nezávisle vypínatelné v Nastavení).
- **Hlavní navigace (4 záložky ve spodní liště):**
  1. **Učení** – klikatá cesta lekcí L1–L16 s podkapitolami A–E ve stylu Duolinga + vstup do větve *Odborná lexika*.
  2. **Procvičování** – *Opakování chyb*, *Dril silných sloves*, *Sloh a Ústní příprava*.
  3. **Přehledy** – *Slovník* a *Přehled gramatiky*.
  4. **Nastavení** – denní cíl, motiv (systém/světlý/tmavý), zvuky a vibrace, vlastní Gemini API klíč, Export/Import zálohy progresu, informace o verzi a kontrola aktualizací.

---

## 8. Technická architektura, perzistence, distribuce a bezpečnost

### 8.1 Technologický stack
- **Jazyk a UI:** Kotlin (`2.2.10`), Jetpack Compose + Material 3, MVVM + oddělená datová a doménová vrstva.
- **Build & SDK:** Android Gradle Plugin `9.4.1`, `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37`.
- **Knihovny:** Kotlinx Serialization (parsování JSON obsahu), Room (SQLite perzistence progresu a SRS), Jetpack DataStore (uživatelské preference), Android EncryptedSharedPreferences / Keystore (lokální uložení případného Gemini API klíče uživatele), Android `TextToSpeech` a `SpeechRecognizer`, `HttpURLConnection` / Ktor / OkHttp pro kontrolu aktualizací a Gemini API.
- **Identifikátor aplikace (`applicationId`):** před prvním vydáním změnit výchozí `com.example.ingelingo` na finální **`cz.ingelingo.app`** a poté jej již **nikdy neměnit** (podmínka pro aktualizaci přes stávající instalaci bez ztráty dat).

### 8.2 Zachování progresu při aktualizacích
Aby si uživatelé mohli nainstalovat novou verzi APK přes starou a nikdy nepřišli o svůj postup:
1. **Neměnné `applicationId` (`cz.ingelingo.app`)** a **neměnný release podpisový klíč** pro všechna vydání.
2. **Bezpečné databázové migrace (Room):**
   - Každá změna schématu databáze musí mít explicitní `Migration` a exportované schéma (`exportSchema = true`) ověřené migračním testem.
   - Je přísně zakázáno používat `fallbackToDestructiveMigration()`.
3. **Stabilní identifikátory obsahu:**
   - Všechny lekce, podkapitoly, slovíčka a cvičení v JSON souborech mají stabilní ID. Při doplňování nebo opravách obsahu se existující ID nemění (případně se stará položka označí jako neaktivní).
4. **Ruční Export / Import zálohy:**
   - V Nastavení bude funkce pro export kompletního progresu uživatele (XP, streak, dokončené lekce, historie chyb) do JSON souboru (přes Android Storage Access Framework) a jeho následný import na novém telefonu či po přeinstalaci.

### 8.3 Podepisování APK, `.gitignore` a automatická distribuce (CI/CD)
Před prvním pushem na GitHub je nutné zajistit:
1. **Úprava `.gitignore`:** zajistit ignorování lokálních tajných a citlivých souborů:
   - `.src-de/` (již v `.gitignore`, zachovat)
   - `local.properties`
   - `*.jks`, `*.keystore`
   - `keystore.properties`, `signing.properties`, `secrets.properties`, `.env`
   - `*.apk`, `*.aab`
2. **Podpisové klíče (Keystore):**
   - Vygenerovat produkční release keystore (`.jks`) mimo verzované soubory a bezpečně jej zálohovat u autora.
   - Gradle `signingConfigs.release` bude číst přihlašovací údaje z lokálního `keystore.properties` (pro lokální release buildy) nebo z proměnných prostředí (pro CI).
3. **GitHub Actions CI/CD:**
   - Workflow spouštěný při vytvoření git tagu `v*` (např. `v1.0.0`):
     - Dekóduje keystore z **GitHub Secrets** (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
     - Spustí unit testy.
     - Sestaví podepsané release APK (`./gradlew assembleRelease`).
     - Automaticky vytvoří **GitHub Release** a přiloží výsledné podepsané APK.
4. **Kontrola aktualizací v aplikaci:**
   - Aplikace (na vyžádání v Nastavení nebo nenápadně při startu s omezením frekvence) dotáže veřejné GitHub Releases API (`releases/latest`), porovná verzi s `BuildConfig.VERSION_NAME` / `VERSION_CODE` a při dostupnosti nové verze nabídne stažení a instalaci nového APK (s případným popisem změn z Release notes).

---

## 9. Fázování vývoje (Roadmapa)

1. **Fáze 0 – Příprava repozitáře a distribuční infrastruktury (před prvním pushem):**
   - Změna `applicationId` a namespace na `cz.ingelingo.app`.
   - Rozšíření `.gitignore` o keystore, podpisové konfigurace a build artefakty.
   - Vygenerování release keystore, nastavení `signingConfigs` v Gradle a vytvoření GitHub Actions workflow pro automatické podepsané releasy.
   - První čistý commit a push na GitHub.
2. **Fáze 1 – MVP (`v1.0`):**
   - Základní architektura (Room DB + migrace, JSON loader, DataStore), navigace (4 záložky), Material 3 (světlý/tmavý režim), zvuky/haptika.
   - Cesta lekcí (Duolingo styl), gamifikace (XP, streak, denní cíl, přeskočení lekce testem).
   - 5 základních typů cvičení: výběr z možností, doplňování psaním (s přísnou kontrolou a lištou `ä/ö/ü/ß`), skládání věty z dlaždic, překlad CZ↔DE, přiřazování dvojic.
   - *Opakování chyb*, *Přehled gramatiky*, *Slovník*, kontrola aktualizací z GitHub Releases.
   - **Kompletní obsah pro Lekce 1 a 2 (podkapitoly A–E).**
3. **Fáze 2 – Rozšíření A1 (`v1.x`):**
   - Další typy cvičení: Poslech (TTS), Mluvení (STT), Převod času, Čtení s porozuměním a řazení vět.
   - *Dril silných sloves* (kompletní seznam z `Silná slovesa.pdf`), samostatná větev *Odborná lexika*, Export/Import zálohy progresu.
   - Postupné doplnění **Lekcí 3–10 (A1)** po jednotlivých lekcích.
4. **Fáze 3 – A2 & Zkoušková příprava (`v2.0`):**
   - Modul *Sloh a Ústní příprava* (offline šablony, vzory, řízené skládání, kartičky + volitelná integrace Gemini API s vlastním klíčem uživatele).
   - Postupné doplnění **Lekcí 11–16 (A2)**.
