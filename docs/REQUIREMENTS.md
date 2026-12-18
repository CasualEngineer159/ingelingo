# IngeLingo – Projektové požadavky

Tento dokument shrnuje aktualizovanou produktovou vizi, pedagogickou metodiku, funkční i technické požadavky a roadmapu mobilní aplikace **IngeLingo** (aktuálně ve stavu `v0.7.0`: 3D hora, nový výukový engine s 12 typy úloh, 3× pooly s řízenou náhodností, PC editor obsahu a Debug Pre-release pipeline).

---

## 1. Účel a cíl projektu

**IngeLingo** je nativní Android aplikace inspirovaná Duolingem, navržená na míru pro přípravu studentů Fakulty strojní ČVUT na magisterskou zkoušku z německého jazyka (podle učebnic *DaF im Unternehmen A1* a *A2*, lekce 1–16).

- **Hlavní cíl:** Systematické osvojení německé gramatiky (v návaznosti na sekce *Grammatik im Überblick* v učebnicích) a jádrové slovní zásoby v kontextu reálných pracovních i běžných situací a komplexní příprava na všechny části zkoušky (gramatika, čtení s porozuměním, poslech, sloh, ústní část včetně odborné technické lexiky).
- **Co aplikace není:** Nejde o pouhé mechanické memorování všech ~2 000 slovíček z učebnic. Aplikace představí v každé lekci nejprve dávku nejdůležitějších slovíček a frází a další slovíčka zapojuje postupně v kontextu během procvičování, s možností kdykoliv si kliknout na libovolné německé slovo a zobrazit si jeho překlad i progresivní přehled tvarů.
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

## 3. Zdrojové podklady, autorská práva a AI obsahová pipeline

### 3.1 Lokální zdroje (`.src-de/`)
Všechny fakultní podklady jsou uloženy výhradně lokálně ve složce `.src-de/`, která **zůstává v `.gitignore` a nesmí se nikdy dostat do Gitu ani do výsledného APK**:
- `Daf_im_Unternehmen_A1.pdf` (239 stran, sken bez textové vrstvy, lekce 1–10)
- `Daf-im-Unternehmen-A2.pdf` (244 stran, sken bez textové vrstvy, lekce 11–20; pro kurz se využívají lekce 11–16)
- `A1 Wortschatz L 1 - 10 N - Č.pdf` (slovníček A1 s textovou vrstvou)
- `A2 Wortschatz L 11 - 20 N-Č.pdf` (slovníček A2 s textovou vrstvou)
- `Silná slovesa.pdf` (seznam silných a smíšených sloves – infinitiv, 2. os. j. č. přít. času, préteritum, příčestí minulé + pomocné sloveso `sein`, český překlad)

### 3.2 Veřejný repozitář a autorská práva
- GitHub repozitář projektu je **veřejný** (mimo jiné pro kontrolu nových verzí přes GitHub Releases API z aplikace).
- Obsah učebnic *DaF im Unternehmen* (Ernst Klett Sprachen) je chráněn autorským právem. Jednotlivá slovíčka a gramatická pravidla jako fakta lze použít, ale do repozitáře se **nesmí ukládat skeny ani doslovně přepsané texty, dialogy či cvičení z učebnic**.
- Veškeré cvičební věty, dialogy, čtecí texty, vzorové slohy a česká gramatická vysvětlení musí být **autorské (nové věty a parafráze zasazené do strojírenského a studentského kontextu ČVUT)**.

### 3.3 Postupná tvorba obsahu pomocí AI
- Obsah lekcí vzniká postupně lekci po lekci (L1 → L16) podle závazného metodického manuálu v [`docs/AI_LESSON_AUTHORING_GUIDE.md`](AI_LESSON_AUTHORING_GUIDE.md), který definuje rozpočty kroků, konvence ID, JSON schéma a validační checklist.
- Výsledný obsah je uložen jako strukturované JSON soubory v `app/src/main/assets/content/` (`catalog.json`, `lexicon.json`, `answer_overrides.json`, `lesson_01.json` … `lesson_16.json`) a přibalen přímo do APK – aplikace funguje **100% offline**.
- Centrální `lexicon.json` slouží jako sdílená databáze lemmat, překladů a morfologických tvarů pro klikatelný překlad i vestavěný Slovník.
- Centrální `answer_overrides.json` uchovává dodatečně schválené správné odpovědi podle `exerciseId` odděleně od souborů lekcí; aplikace si jej navíc umí volitelně tiše aktualizovat z GitHubu i mezi vydáními nového APK.

---

## 4. Pedagogické pilíře (Věda o učení v praxi)

Metodika každé lekce staví na pěti ověřených principech efektivního učení jazyků:

1. **Aktivní vybavování (*Retrieval Practice*):**
   - Pasivní čtení učebnicových tabulek je nahrazeno neustálým aktivním testováním. Výklad je vždy krátký a okamžitě následují cvičení, která studenta nutí si pravidlo či slovo vybavit z paměti.
2. **Rozpoznávání vzorců (*Noticing Patterns*):**
   - Každé gramatické pravidlo se nejprve ukazuje na srozumitelných kontrastních příkladech, aby mozek zachytil strukturu. Každá chyba okamžitě zobrazí správnou odpověď a stručné české vysvětlení, a chybně zodpovězená úloha se na konci průchodu vrátí k opravě.
3. **Rozložené opakování (*Spaced Repetition*):**
   - Vyšší úrovně zvládnutí (Stříbro, Zlato) podporují rozestup mezi sezeními pomocí měkkého cooldownu (konsolidace paměti přes spánek). Stříbrné průchody, stany a dlouhodobé „odrolení“ zlatých stanů aktivně vracejí starší látku a minulé chyby těsně před zapomenutím.
4. **Zóna nejbližšího vývoje (*Zone of Proximal Development*, ZPD):**
   - Průchody postupují plynule od podpůrných úloh k samostatné produkci. Nová rozšiřující slovíčka v gramatických blocích (vlajky B–D) se zavádějí po **jednom novém prvku ve známé větě** a jsou ve větě vizuálně zvýrazněna (fialové podbarvení / odlišení přes `newWordIds`).
5. **Komunikativní kompetence (*Communicative Competence*):**
   - Od mechanického doplňování koncovek postupuje každá lekce k poslechu reálné mluvené němčiny (TTS), čtení souvislých pracovních textů, řazení vět, volitelnému mluvení (STT) a od L4 i k řízené tvorbě krátkých textů.

---

## 5. Nová struktura kurzu (Lekce 1–16 + Odborná lexika)

Na 3D modelu hory odpovídá každá z **16 lekcí (L1–L10 = A1, L11–L16 = A2)** pevně **4 vlajkám (A–D)** a **1 závěrečnému stanu (E)**:

- **Vlajka A – Slovní zásoba a fráze lekce:** Představí nejdůležitější jádrová slovíčka a komunikační fráze dané lekce (~20–30 položek rozdělených mezi Bronz a Stříbro/Zlato) a ihned je procvičí v základních větách.
- **Vlajky B, C, D – Gramatická pravidla (*Grammatik im Überblick*):** Tři didakticko-gramatické bloky sestavené postupně přesně podle sekcí *Grammatik im Überblick* v učebnicích (rozsáhlejší pravidlo se rozdělí na 2 vlajky, drobnější pravidla se spojí do jednoho bloku). Během procvičování gramatiky vlajky B–D organicky přihazují dalších ~15–25 rozšiřujících slovíček dané lekce (celkem ~40–55 aktivně procvičených slov/frází na lekci).
- **Stan E – Závěrečný opakovací test lekce:** Souhrnný kontrolní test propojující slovní zásobu, všechny tři gramatické bloky i kumulativní opakování starších lekcí – **zcela bez možnosti klikatelně překládat slovíčka**.

### 5.1 Kanonické rozdělení lekcí L1–L16 (A–D + Stan E)

| Lekce | Název a úroveň | Vlajka A (Slovní zásoba a fráze) | Vlajka B (Gramatika 1) | Vlajka C (Gramatika 2) | Vlajka D (Gramatika 3) | Stan E |
|---|---|---|---|---|---|---|
| **L1** | *Herzlich willkommen!* (A1) | Pozdravy, země, kontinenty, povolání, abeceda, čísla 1–10, vizitka | Časování sloves v prézentu (`sein, heißen, kommen, arbeiten` – `ich, du, er/sie, Sie`) | Oznamovací věta a W-otázky (sloveso na 2. místě) | Zjišťovací otázky (`Ja-/Nein-Fragen`) a vedení úvodního rozhovoru | Souhrn L1 |
| **L2** | *Neu in der Firma* (A1) | Oddělení/funkce ve firmě, čísla 11–bilion, státní příslušnost, jazyky, procenta | Určitý člen v nominativu, množné číslo, složená jména (*Komposita*) | Časování pravidelných sloves v prézentu (všechny osoby) a osobní zájmena v nom. | Slovosled a inverze podmětu | Souhrn L2 + mix L1 |
| **L3** | *Arbeitsalltag* (A1) | Kancelářský nábytek, technika, barvy, firma, základní e-mail | Určitý, neurčitý a nulový člen v nom. + `Welch-?` v nom. | Sloveso `haben` a předmět ve 4. pádě (*Akkusativ*) | Rozlišování Nominativ vs. Akkusativ v praxi a firemním e-mailu | Souhrn L3 + mix |
| **L4** | *Termine wann und wo?* (A1) | Hodiny (ofic./neofic.), denní doby, dny, měsíce, roční období, řadové číslovky, letopočty | Zápor `nicht` vs. `kein-` v nom. a akk. | Časové předložky (`am, im, um, bis, von…bis, vom…bis, vor, nach`) | Osobní zájmena v akuzativu a spojky na 0. místě (`aber, denn, und, oder`) | Souhrn L4 + mix (od Stříbra krátký sloh) |
| **L5** | *Das Werk* (A1) | Úseky závodu, prohlídka podniku, bezpečnost práce, organizační struktura, média | Modální slovesa v prézentu (`dürfen, können, müssen, wollen, möchte-`) | Větný rámec (*Satzklammer*) + místní a časové údaje s `in` a `an` | Préteritum `haben` (`hatte`) a `sein` (`war`) | Souhrn L5 + mix |
| **L6** | *Ein Arbeitsessen* (A1) | Jídla, nápoje, restaurace, placení, počasí, rodina, koníčky | Přivlastňovací členy (*Possessivartikel*) v nom. a akk. | Slovesa se změnou kmenové samohlásky v prézentu (`a→ä`, `e→i/ie`) | Modální sloveso `mögen` vs. `möchte-` a small talk v restauraci | Souhrn L6 + mix |
| **L7** | *Wo finde ich Sie?* (A1) | Popis cesty, orientace, dopravní prostředky, stěhování a balení | Slovesa s odlučitelnou předponou v prézentu a s modálními slovesy | Rozkazovací způsob (*Imperativ* – `Sie`, `du`, `ihr`) | Místní a směrové předložky při popisu cesty | Souhrn L7 + mix |
| **L8** | *Einladung zum Firmenjubiläum* (A1) | Strojírenství, konstrukce a výroba, plánování firemní oslavy, letní dovolená | Časové předložky `ab`, `seit`, modální sloveso `sollen` a návrhy (`Sollen/Wollen wir…?`) | *Perfekt* – větný rámec a tvorba příčestí minulého (*Partizip II*) | *Perfekt* se slovesem `sein` (pohyb, změna stavu) | Souhrn L8 + mix |
| **L9** | *Der erste Tag bei Holzer* (A1) | Oddělení a úkoly, vyúčtování cestovních nákladů, příkazy a práce na PC | *Perfekt* se slovesem `haben` a volba `haben` vs. `sein` | *Perfekt* u sloves s odlučitelnou/neodlučitelnou předponou a sloves na `-ieren` | Ukazovací zájmena `dies-`, `der/das/die` a `Welch-?` v nom./akk. | Souhrn L9 + mix |
| **L10** | *Eine Dienstreise* (A1) | Spoje a cestování, předpověď počasí, oblečení, vývoj a obrat firmy, snídaně | Konstrukce `nicht / kein- …, sondern` | Modální slovesa v préteritu (`durfte, konnte, musste, sollte, wollte`) | Souhrnné upevnění minulých časů A1 (*Perfekt* vs. *Präteritum* u `sein/haben` a modálních sloves) | Souhrn L10 + mix (závěr A1) |
| **L11** | *Feier mit Kollegen* (A2) | Rozlučková oslava, dárky, catering, jídlo a nápoje, blahopřání | Předmět ve 3. pádě (*Dativ* – členy a mn. č. `-n`) | Osobní zájmena v dativu a slovesa pojící se s dativem | Slovosled ve větách s dativním a akuzativním předmětem | Souhrn L11 + mix |
| **L12** | *Die neue Wohnung* (A2) | Byt, vybavení, nábytek, nájem, lokalita a infrastruktura | *Wechselpräpositionen* (`Wohin? Akk.` vs. `Wo? Dat.`) | Dvojice sloves (`stellen/stehen`, `legen/liegen`, `setzen/sitzen`, `hängen`, `stecken`) v prézentu a perfektu | Skloňování přídavných jmen před podstatným jménem bez členu | Souhrn L12 + mix |
| **L13** | *Eine Ausbildung zu …* (A2) | Vyučení a duální vzdělávání, strojírenství, historie a rozvoj firmy, rodina | `n-Deklination` | *Präteritum* pravidelných a nepravidelných (silných) sloves | *Präteritum* smíšených sloves a volba *Präteritum vs. Perfekt* ve vyprávění | Souhrn L13 + mix |
| **L14** | *Home-Office, aber wie?* (A2) | IT příslušenství, stížnosti a reklamace, telefonování na hotline, návody | Slovosled vedlejších vět (*Nebensätze*) + příčinné věty s `weil` a `da` | Podmínkové vedlejší věty s `wenn` (včetně postavení na 1. místě) | Vedlejší věty s `dass` a kombinace `weil / da / wenn / dass` | Souhrn L14 + mix |
| **L15** | *Dienstleistungen* (A2) | Správa budov, úklidové služby, třídění odpadu, hlášení závad, časové pořadí | Zvratná slovesa a zvratná zájmena (*Reflexivpronomen* v Akk. i Dat.) | Skloňování přídavných jmen po určitém členu | Skloňování přídavných jmen po neurčitém, záporném a přivlastňovacím členu (a kontrast bez členu) | Souhrn L15 + mix |
| **L16** | *Auf Geschäftsreise* (A2) | Vybavení hotelu, rezervace pokoje, letiště, cestování, památky, reklamace | Nepřímé tázací věty (s tázacím slovem i `ob`) | Časové vedlejší věty s `wenn` vs. `als` | Vyjadřování směru (`hin-/her-`, `hinaus/raus`…) a souhrnná integrace A2 | Souhrn L16 + finální A2 mix |

### 5.2 Samostatná větev „Odborná lexika“
Mimo trasu L1–L16 na hoře je v aplikaci samostatná sekce **Odborná lexika**, zaměřená na technickou slovní zásobu zkoušenou u ústní části:
- **Kategorie:** Geometrie (útvary, tělesa, rozměry), Matematické operace (sčítání, odčítání, násobení, dělení, zlomky), Nářadí a dílna, Automobil a doprava (volant, řidič, spolujezdec, části vozu), Stroje a materiály, Počítač a kancelářská technika (obrazovka, klávesnice apod.).
- Výchozí sadu pojmů sestaví AI; datová struktura umožní snadnou náhradu či doplnění podle oficiálního fakultního seznamu.

---

## 6. Průběh lekcí, úrovně, životy a cvičení

### 6.1 Tři úrovně každé vlajky a stanu (Bronz → Stříbro → Zlato)
Každá vlajka (A–D) i stan (E) má tři postupné úrovně splnění, přičemž kompletní zvládnutí celé lekce je koncipováno na **několik hodin studia rozložených přes více sezení**:

- **Průchod vlajkou (A–D): ~12–15 minut (~20–25 kroků):**
  1. **Bronzová úroveň (*Základní osvojení*):**
     - Proložený didaktický mikro-výklad bez ztráty karabinek: u vlajky A dávky po **4–5 slovíčkách** (`VOCAB_INTRO`), u vlajek B–D sekvence `GRAMMAR_INTRO` (objevování vzorce + přehledná tabulka + 1–2 zahřívací ověřovací kroky).
     - Bezprostředně navazuje řízené procvičování (~18–22 ostrých úloh, lehká → střední obtížnost).
  2. **Stříbrná úroveň (*Aktivní upevnění + návrat látky*):**
     - Stručné 1-kartové připomenutí jádra pravidla či nové sady slovíček.
     - ~20–24 ostřejších úloh s převahou aktivního psaní, rozšiřujících slovíček v kontextu a **~20 % návratu starší látky** (*Interleaving + Spaced Repetition*).
  3. **Zlatá úroveň (*Zkoušková produkce*):**
     - Bez úvodního taháku; ~20–25 náročných zkouškových úloh (překlady CZ→DE, delší doplňování, poslech, čtení s porozuměním, převody časů, volitelně mluvení).
  - **Oprava chyb:** Každá chybně zodpovězená úloha se na konci průchodu vrátí k povinnému opravení (bez ztráty dalších karabinek v opravném kole, pokud už průchod nespadl).

- **Průchod stanem (E – závěrečný test lekce): ~15–20 minut (~25–30 úloh):**
  - Pro pokus o **Bronzový / Stříbrný / Zlatý stan** musí mít uživatel všechny 4 vlajky (A–D) dané lekce splněné **nejméně na stejnou úroveň**.
  - Složení: **75–80 % aktuální lekce** (rovnoměrně ze všech 4 vlajek A–D) + **20–25 % kumulativního opakování starších lekcí** (od L2 výš, přednostně z fronty minulých chyb SRS).
  - **Bronzový stan:** Ověřuje pevné zvládnutí jádrové slovní zásoby a všech 3 gramatických bloků lekce.
  - **Stříbrný a Zlatý stan:** Systematicky zařazují zkouškové formáty z FS ČVUT – čtení s porozuměním, doplňování slov z nabídky do textu, logické/chronologické řazení vět a od L4 výše také krátký řízený sloh (20–40 slov).

### 6.2 Tři životy (karabinky) a přísné vyhodnocování
- **3 karabinky na každý průchod:** Každá chyba v ostré úloze ubere 1 karabinku. Při **3. chybě (0 karabinek)** průchod okamžitě končí a uživatel jej musí zopakovat od 1. úlohy (bez jakéhokoliv nuceného časového trestu či čekání na dobití životů).
- **Imunita didaktického úvodu a mluvení (`SPEAKING`):** Úvodní didaktické karty (`VOCAB_INTRO` včetně mikrofonního nácviku výslovnosti u jednotlivých slovíček, `GRAMMAR_INTRO` včetně zahřívacího kroku) ani samostatné úlohy mluvení (`SPEAKING`) karabinky neberou a nezapisují chyby do SRS. U `SPEAKING` se rozpoznává výhradně hlas (`SpeechRecognizer` v `de-DE` bez možnosti ruční editace textu), tlačítko **„Přeskočit“** se odemkne až po **3 neúspěšných pokusech** (případně ihned, pokud zařízení nemá dostupné STT nebo je zamítnut mikrofon) a věty nepoužívají města, firmy ani česká jména.
- **Zkoušková přísnost psaných odpovědí:** Chybná koncovka, nesprávný člen nebo malé písmeno na začátku německého podstatného jména se vždy počítá jako chyba. Tolerují se jen přebytečné bílé znaky a volitelná koncová interpunkce (`.`, `?`, `!`).
- **Přehlásky a ostré s (`ae/oe/ue/ss` místo `ä/ö/ü/ß`):**
  - V **Bronzu a Stříbře** vlajek se taková odpověď (pokud je zbytek zcela správně) vyhodnotí jako **„Skoro správně“** – zobrazí žluté upozornění na správný pravopis a **karabinku nebere**.
  - Ve **Zlaté úrovni vlajek, ve stanu (všech úrovní) a v test-outu** se náhrada `ae/oe/ue/ss` bere jako **plná chyba (ztráta karabinky)**.
- **Rychlá lišta německých znaků:** Nad klávesnicí je vždy lišta s tlačítky pro vložení `ä`, `ö`, `ü`, `ß` (a velkých `Ä`, `Ö`, `Ü`).
- **Rozšiřitelné uznávání více správných variant:**
  - `AnswerEvaluator` podporuje kromě prostých řetězců kompaktní šablonovou syntaxi: `(varianta1|varianta2)` pro povinný výběr a `[volitelné slovo]` pro nepovinné části věty, a při vyhodnocení vždy slučuje seznam `acceptableAnswers` z lekce se záznamy z centrálního `answer_overrides.json`.
- **Sporné odpovědi v reálném čase (Hybridní AI rozhodčí + ruční offline uznání):**
  - Pokud je u otevřené psané úlohy (`TRANSLATION`, `FILL_IN_BLANK`, `TENSE_TRANSFORM`, `LISTENING` diktát) uživatelova odpověď označena jako chybná, může klepnout na **„Moje odpověď měla být uznána“**:
    - **Online (AI rozhodčí přes bezplatný Cloudflare Worker):** Worker zavolá Gemini API (free-tier klíč je uložen výhradně v secretu Workeru mimo APK), které vyhodnotí, zda je odpověď gramaticky a významově zkouškově uznatelná. Při kladném verdiktu aplikace **okamžitě vrátí karabinku a úlohu uzná** + nabídne jedním kliknutím nahlásit variantu pro trvalé doplnění do `answer_overrides.json`.
    - **Offline / nedostupnost AI:** U otevřených psaných úloh může uživatel po prvotním rozbalení sporu zvolit **ruční uznání silou**, které je chráněno **potvrzovacím dialogem s 5s odpočtem (`CountdownConfirmDialog`)**; po potvrzení se vrátí karabinka a případ se automaticky odešle do Google Formuláře (nebo uloží do offline fronty v Room). (U jednoznačných úloh jako `MULTIPLE_CHOICE` tato možnost není.)

### 6.3 Klikatelný překlad a progresivní morfologická tabulka (Tap-to-Translate)
- Všechna německá slova v textech zadání a čtecích textech napříč lekcemi jsou zanesena v centrálním **`lexicon.json`** (100% pokrytí tokenů kurzu), včetně mapování ohnutých tvarů (*surface forms*) na základní lemma.
- **Kde klikání funguje:**
  - Ve **všech 3 úrovních vlajek (Bronz, Stříbro, Zlato)** při klepnutí na libovolné německé slovo v zadání, příkladové větě nebo čtecím textu.
  - **Kde nefunguje:** Nikdy na tlačítkách možností (`MULTIPLE_CHOICE`) ani na dlaždicích (`TILE_BUILDER`), aby nekolidovalo s výběrem odpovědi a neprozrazovalo řešení.
  - **Ve stanu (E) a v test-outu** je klikatelný překlad **kompletně vypnutý**.
- **Progresivní odemykání tabulky tvarů po lekcích:** Po kliknutí na slovo se otevře spodní karta s českým překladem, TTS výslovností a **morfologickou tabulkou odemčenou pouze do úrovně lekce, které uživatel dosáhl** (aby nebyl zahlcen neprobranou gramatikou):
  - **Od L1:** základní tvar + překlad (+ tvary přítomného času u probraných sloves),
  - **Od L2:** určitý člen (`der/die/das`) + množné číslo podstatných jmen,
  - **Od L3:** 4. pád (*Akkusativ*),
  - **Od L5:** préteritum `haben` / `sein` + modální slovesa,
  - **Od L7:** odlučitelnost předpony + *Imperativ*,
  - **Od L8–L9:** *Perfekt* (pomocné sloveso `haben`/`sein` + *Partizip II*),
  - **Od L10:** préteritum modálních sloves,
  - **Od L11:** 3. pád (*Dativ*) a dativní předložkové/slovesné vazby,
  - **Od L12:** *Wechselpräpositionen* (Akk. vs. Dat.),
  - **Od L13:** *Präteritum* všech sloves + poznámka `n-Deklination`.

### 6.4 Podporované typy kroků a cvičení (12 typů)
Finální JSON schéma od přepracované Lekce 1 podporuje všech 12 typů kroků:
1. **`VOCAB_INTRO` (didaktická karta):** Dávka 4–5 slovíček s členem, množným číslem, překladem, krátkou příkladovou větou, TTS výslovností, dobrovolným tlačítkem mikrofonu pro vyzkoušení výslovnosti přímo na kartě (bez ztráty karabinek) a volitelným 1 zahřívacím výběrem.
2. **`GRAMMAR_INTRO` (didaktická karta):** Krátký český výklad s důrazem na vzorec (zvýrazněné koncovky/slovosled), kompaktní tabulkou a 1–2 zahřívacími kroky bez ztráty karabinky.
3. **`MULTIPLE_CHOICE`:** Výběr jedné správné odpovědi ze 4 možností.
4. **`FILL_IN_BLANK`:** Doplňování chybějícího tvaru slova, koncovky, členu či předložky psaním do věty.
5. **`TILE_BUILDER`:** Skládání německé věty ze slovních dlaždic (včetně větného rámce a vedlejších vět).
6. **`TRANSLATION`:** Překlad `CS_TO_DE` nebo `DE_TO_CS` psaním (případně s pomocí slovního banku v nižší úrovni), s podporou více přijatelných variant (`acceptableAnswers`).
7. **`MATCHING_PAIRS`:** Spojování dvojic slovíček nebo začátků a konců vět.
8. **`LISTENING`:** Vestavěný německý TTS (`de-DE`) včetně tlačítka pro zpomalené přehrání (`0.7×`); uživatel větu napíše nebo vybere správnou odpověď.
9. **`READING_COMPREHENSION`:** Souvislý autorský firemní/technický text se dvěma podrežimy známými ze zkoušky: otázky s porozuměním nebo doplňování nabízených slov do mezer v textu (*cloze*).
10. **`SENTENCE_ORDER`:** Chronologické nebo logické seřazení 4–6 vět (e-mail, popis postupu práce, sled událostí).
11. **`TENSE_TRANSFORM`:** Převod zadané věty či slovesa do jiného času nebo způsobu (prézens ↔ perfektum ↔ préteritum, případně rozkazovací způsob).
12. **`SPEAKING`:** Hlasové cvičení (`SpeechRecognizer` v `de-DE`, **bez možnosti ruční editace rozpoznaného textu**) nasazované napříč **všemi úrovněmi vlajek A–D (Bronz, Stříbro i Zlato)** – nikdy ve stanu E ani v Test-outu. Mluvení je čistě bez trestných bodů: nebere karabinky a nezapisuje chyby do SRS; uživatel se snaží větu správně vyslovit (tlačítko **„Přeskočit“** se odemkne po **3 neúspěšných pokusech**, případně ihned pokud zařízení nemá dostupný mikrofon/STT). V mluvených větách se nepoužívají názvy měst, firem ani česká jména – pouze běžná německá slovní zásoba a standardní německá jména pro spolehlivé rozpoznání.

### 6.5 Zpětná vazba (chybějící odpovědi i hlášení bugů)
- **Kde lze hlášení odeslat:** Přímo z chybového banneru v úloze (*„Nahlásit chybu v úloze“*), z horní lišty cvičení i z levého menu / Nastavení (*„Nahlásit chybu“*).
- **Anonymní odesílání na pozadí přes Google Formulář (bez přihlašování):** Uživateli se zobrazí pouze jednoduchý dialog s **jedním textovým polem** (*„Co se stalo?“*). Na pozadí aplikace na `formResponse` endpoint Google Formuláře odešle text uživatele, strukturovaný JSON kontext a automaticky zachycený log nedávných chyb či pádu (`AppErrorLogger`), aniž by uživatel technická data vůbec viděl nebo potřeboval jakýkoliv účet.
- **Automatický report při uznání odpovědi silou:** Pokud uživatel u otevřené psané úlohy zvolí *„Uznat odpověď silou (vrátí karabinku)“*, aplikace karabinku vrátí a automaticky na pozadí odešle report do Google Formuláře s kontextem úlohy i zadaným textem.
- **Offline fronta a automatické doposlání:** Bez internetu se hlášení bezpečně uloží do Room (`pending_feedback`) a při příštím spuštění aplikace s připojením se na pozadí tiše odešlou.
- **Přeposílání do GitHub Issues & tiché doplňování odpovědí:** Google Tabulka napojená na formulář může pomocí Google Apps Scriptu automaticky zakládat GitHub Issues (`answer-report` / `bug`), a aplikace si nově schválené varianty z `answer_overrides.json` stahuje automaticky při startu (případné HTTP 404 u ještě nepublikovaného souboru tiše ignoruje).

---

## 7. Doplňkové režimy a zkoušková nadstavba

1. **Opakování chyb (SRS):** Fronta úloh, ve kterých uživatel chyboval, plánovaná algoritmem rozloženého opakování pro cílené odstraňování slabin.
2. **Dril silných sloves:** Samostatný dril vycházející ze seznamu `Silná slovesa.pdf` (infinitiv → 2. os. j. č. přít. času → préteritum → příčestí minulé + `haben`/`sein`), odemykaný postupně podle dosažených lekcí.
3. **Přehled gramatiky:** Offline české tabulky a vysvětlení členěné po lekcích L1–L16 i tematicky; každé cvičení má přímý odkaz (`grammarRefId`) do příslušné sekce.
4. **Slovník:** Prohledávatelný DE ↔ CZ slovník napojený na centrální `lexicon.json` a Odbornou lexiku, s filtrováním podle lekce a TTS výslovností.
5. **Příprava na sloh a ústní část:**
   - **Offline základ:** Vzorové slohy (20–40 slov pro SMS z cesty, pozvánku, odpověď, e-mail rodičům, brigádu, výlet), řízené skládání po větách, kontrolní seznam před odevzdáním a konverzační kartičky pro ústní část (*Sprechen A2*).
   - **Volitelné AI hodnocení (Gemini API):** Korektura vlastního slohu a simulovaný ústní rozhovor přes **vlastní API klíč uživatele** zadaný v Nastavení (uložený výhradně lokálně v zabezpečeném úložišti; bez klíče je funkce skryta).

---

## 8. 3D hora, gamifikace, motivace k vracení a UI/UX

### 8.1 3D hora a navigace
- Hlavní obrazovkou kurzu je interaktivní **3D nízkopolygonální hora** (`ingelingo_mountain.glb`, OpenGL ES 3.0) s klikatou cestou od L1 na úpatí přes skalní tunel, dřevěnou lávku a horolezecké skoby až k vrcholové vlajce za L16.
- Na hoře je rozmístěno 16 stanů (s plovoucími štítky např. `L4 - 740 m` viditelnými v obou pohledech) a 64 vlajek A–D (s popisky `4A`–`4D` viditelnými v přiblíženém pohledu).
- **Dva pohledy a dva režimy orientace (přepínatelné v Nastavení):**
  - *Celá hora (`OVERVIEW`):* 360° orbit kolem celé hory s přímým skokem klepnutím na jakýkoliv stan/štítek/vlajku a tlačítkem *„Moje pozice“*.
  - *Přiblížený pohled:* buď **Po lekcích (mezi stany)** (výchozí – automaticky orámuje celou trasu mezi předchozím a aktuálním stanem a nabízí postranní šipky `<` / `>`), nebo **Volný posuv po trase** (plynulý 1-prstový posun po trajektorii).
- **Vizuální styl a navigace aplikací:**
  - **Výhradně světlý režim s modrou oblohou** (sladěný s 3D horou).
  - **Levé rozbalovací menu (Navigation Drawer):** nahradilo původní spodní lištu; obsahuje položky *Výstup na horu*, *Procvičování*, *Přehledy (Slovník & Gramatika)* a *Nastavení*.
  - Zvukové efekty a haptika nezávisle vypínatelné v Nastavení.

### 8.2 Barvy stavů na 3D hoře, odemykání a test-out
- **Stavová paleta vlajek a štítků stanů:**
  - **Šedá:** zamčeno.
  - **Modrá:** odemčeno, čeká na splnění Bronzu (aktivní uzel zvýrazněn sytější/světlejší modrou).
  - **Bronzová:** splněna úroveň 1/3 (Bronz).
  - **Stříbrná:** splněna úroveň 2/3 (Stříbro).
  - **Zlatá:** splněna úroveň 3/3 (Zlato).
  - **Odrolený zlatý stan:** zlatá barva se na stanu i štítku vizuálně postupně ztrácí / opadává a pod ní **prosvítá stříbrná** (na první pohled odlišitelné od čistého zlata i čistého stříbra).
- **Odemčení další lekce:** Následující lekce (např. L2) se na hoře odemkne ihned po splnění **Bronzového stanu** předchozí lekce (L1).
- **Přeskočení lekce testem (*Test-out*):** Pro studenty, kteří část látky již znají – dostupné vždy výhradně u **dalšího neodemčeného stanu na řadě** (jakmile uživatel lekci už načal, Test-out se u ní nenabízí). Úspěšné složení přísného testu lekce (bez překladu, 3 karabinky) nastaví všechny vlajky i stan dané lekce na **Bronz** a odemkne další lekci; Stříbro a Zlato zůstávají k dodělání.

### 8.3 Měkký cooldown pro vyšší úrovně (podpora rozloženého opakování)
Aby student neprojel Bronz, Stříbro a Zlato jedním dechem jen z krátkodobé paměti, platí pro vyšší úrovně **měkký (neblokující) cooldown**:
- Doporučený rozestup: **Stříbro** ideálně od následujícího dne po Bronzu (min. přes jednu noc / 12–24 h), **Zlato** za **2–3 dny** po Stříbru (přesné hodnoty u vlajek a stanů lze doladit při implementaci, minimálně u stanů je tento rozestup povinný).
- **Vizuální indikace:** Pokud cooldown ještě běží, karta průchodu zobrazí **přeškrtnutou plnou odměnu XP**, vedle ní **červeně sníženou hodnotu XP** (např. ~~40 XP~~ → **15 XP**) a odpočet zbývajícího času cooldownu.
- **Potvrzovací dialog při předčasném vstupu:** Pokusí-li se uživatel průchod přesto spustit, otevře se vyskakovací okno s vysvětlením, proč se vyplatí počkat (lepší uložení do dlouhodobé paměti), stejnou informací o sníženém zisku XP a zbývajícím čase, a dvěma tlačítky: *„Počkám na bonus“* a *„Spustit i tak“*.

### 8.4 Dlouhodobé odrolení zlaté úrovně a údržba
- Aby měl uživatel dlouhodobou motivaci udržovat si zvládnuté lekce na 100 % a sbírat XP pro denní **streak**, dochází po delší době k pozvolnému **odrolení zlatých stanů** v rostoucích SRS intervalech: **14 dní → 30 dní → 60 dní** po posledním úspěšném zlacení/obnovení.
- **Ochrana proti zahlcení a trestání:**
  - Současně mohou být ve stavu odrolení nejvýše **2–3 stany** najednou.
  - Odrolení **nikdy nezamyká** žádné již odemčené lekce dále na hoře.
- **Oznámení na mapě:** Pokud je alespoň jeden stan odrolený, zobrazí se na obrazovce hory viditelné, ale nerušivé oznámení (např. kompaktní informační pill/banner v horní části obrazovky s tlačítkem pro přímý skok kamery na odrolený stan).
- **Obnova:** Uživatel obnoví zlato kratším **údržbovým testem** (~5–8 min, ~10–12 úloh bez překladu, 3 karabinky) za plné XP do denního streaku, čímž se stan vrátí na čisté zlato a posune se do dalšího delšího SRS intervalu.

### 8.5 Ekonomika XP, denní streak a Bivak (cílené zmrazení)
- **Podmínka denního streaku:** Denní série se započítá po splnění uživatelova nastavitelného **denního cíle XP** (předvolby v Nastavení: *Pohodový 25 XP*, *Standardní 50 XP*, *Intenzivní 100 XP*).
- **Kanonický ceník XP:**
  - **Vlajky (`A–D`):** Bronz **40 XP** | Stříbro **50 XP** *(při měkkém cooldownu 20 XP)* | Zlato **60 XP** *(při měkkém cooldownu 25 XP)*.
  - **Stany (`E`):** Bronz **80 XP** | Stříbro **100 XP** *(při měkkém cooldownu 40 XP)* | Zlato **120 XP** *(při měkkém cooldownu 50 XP)*.
  - **Údržbový test odroleného zlatého stanu:** **50 XP** (plné XP do denního streaku).
  - **Test-out lekce:** **80 XP**.
  - **Krátká procvičovací seance** (Opakování chyb SRS / Dril silných sloves / Odborná lexika, ~5 min): **25 XP**.
  - **Bonus za čistý výstup:** **+10 XP** za jakýkoliv průchod dokončený bez ztráty karabinky (0 chyb).
- **Cílené zmrazení streaku – žetony „Bivak“:**
  - Uživatel začíná s **1 Bivakem** a získává **+1 Bivak za každých 7 dní aktivního streaku** (maximální zásoba **5 ks**).
  - V kalendáři streaku si může uživatel předem označit libovolné budoucí dny jako **Naplánovaný bivak** (např. zkouškový týden, dovolená bez signálu). V označené dny se streak **nepřeruší ani nepřičte** – bezpečně přezimuje.
  - Pokud uživatel výjimečně zapomene předem, **1 neplánovaný vynechaný den** může nouzově automaticky zachránit volný Bivak ze zásoby.

### 8.6 Pozitivní dopady streaku
Aby měl streak vedle samotného čísla i motivující přínos a nezahltil rozhraní složitými tabulkami, dělí se jeho přínosy na viditelné odměny a tiché bonusy na pozadí:
- **Viditelné odměny (motivace v UI):**
  - Sbírání žetonů **Bivak** (+1 za každých 7 dní, max. 5).
  - **Horolezecké hodnosti a odznaky** za milníky streaku (7, 14, 30, 60, 100 dní – např. *Začátečník → Výletník → Alpinista → Horský vůdce → Král vrcholu*).
  - **Vizuální oživení 3D hory:** za vyšší milníky streaku se v Nastavení odemykají volitelné varianty oblohy (např. *Alpský západ*, *Ranní svítání*).
- **Tiché podpůrné efekty na pozadí (bez explicitního zahlcování uživatele):**
  - *Pevnější tábory:* při streaku 7+ dní se interval odrolení zlatých stanů nenápadně prodlouží o **+25 %**, při 21+ dnech o **+50 %**.
  - *Rychlejší připravenost na Zlato:* při streaku 14+ dní se doporučený měkký cooldown na Zlatou úroveň zkrátí ze **3 dnů na 2 dny**.
- **Zachování zkouškové integrity:** Streak **nikdy** nepřidává 4. život (karabinku) ani nenásobí zisk XP.

---

## 9. Technická architektura, perzistence, distribuce a bezpečnost

### 9.1 Technologický stack a stabilita
- **Jazyk a UI:** Kotlin, Jetpack Compose + Material 3, OpenGL ES 3.0 (`Mountain3DRenderer`), MVVM + oddělená datová a doménová vrstva.
- **Knihovny:** Kotlinx Serialization (JSON), Room (SQLite perzistence), Jetpack DataStore (preference), Android Keystore / šifrované úložiště pro volitelný Gemini klíč, Android `TextToSpeech` a `SpeechRecognizer`.
- **Lokální vývojové nástroje:** Mimo Android APK je v repozitáři pomocný lokální Python **PC Content Editor** ([`tools/content-editor/`](../tools/content-editor/), spouštění `.\editor` nebo `start.bat`) pro vizuální úpravu a živou validaci `catalog.json`, `lesson_XX.json`, `lexicon.json` i `answer_overrides.json` bez balení do APK.
- **Identifikátory buildů:**
  - Produkční `applicationId`: **`cz.ingelingo.app`** (neměnné pro aktualizace bez ztráty dat).
  - Izolovaný vývojový build (`debug`): **`cz.ingelingo.app.debug`** (lze instalovat souběžně vedle produkční verze z GitHub Releases).

### 9.2 Zachování progresu při aktualizacích
1. **Neměnný release podpisový klíč** a `cz.ingelingo.app` pro všechna vydání.
2. **Bezpečné Room migrace (`exportSchema = true`):** Každá úprava databáze (stavy Bronz/Stříbro/Zlato u vlajek i stanů, časová razítka cooldownů, SRS stavy odrolení, kalendář streaku s Bivaky, offline fronta feedbacku i historie losování `exercise_history` v migraci `MIGRATION_3_4`) musí mít explicitní `Migration` ověřenou migračním testem. `fallbackToDestructiveMigration()` je zakázáno.
3. **Stabilní ID obsahu:** ID lekcí, vlajek, stanů, úloh i záznamů v `lexicon.json` jsou po vydání neměnná.
4. **Ruční Export / Import zálohy:** Přenos kompletního progresu do/z JSON souboru přes Android Storage Access Framework.

### 9.3 Bezpečnost repozitáře, volitelný AI rozhodčí a automatická distribuce (CI/CD)
- **`.gitignore`:** Přísně ignoruje `.src-de/`, `*.pdf`, `local.properties`, `*.jks`, `*.keystore`, `keystore.properties`, `signing/`, `local-transfer-bundle/`, `*.apk`, `*.aab`, `*.blend1`, `*.blend2`.
- **Bez secrets v APK:** Veřejná aplikace nikdy neobsahuje Gemini API klíč ani GitHub token. Zpětná vazba se posílá na pozadí do veřejného `formResponse` endpointu Google Formuláře (s volitelným přeposíláním z Google Tabulky do GitHub Issues přes Google Apps Script — viz [`docs/GOOGLE_FORM_GITHUB_BRIDGE.md`](GOOGLE_FORM_GITHUB_BRIDGE.md)). Pouze volitelný real-time AI rozhodčí sporných odpovědí (`/judge-answer`) může využívat tenký bezplatný Cloudflare Worker držící Gemini API klíč mimo APK.
- **Gradle `ignoreAssetsPattern`:** Zajišťuje, že `.blend` / `.blend1` / `.blend2` ze složky `assets/models/` se nikdy nepřibalí do APK (v APK zůstává pouze `ingelingo_mountain.glb`).
- **GitHub Actions CI/CD (dva nezávislé kanály):**
  - Produkční vydání: tag `v*` ([`release.yml`](../.github/workflows/release.yml)) spustí unit testy, sestaví podepsané release APK (`cz.ingelingo.app`) a vydá GitHub Release.
  - Testovací vývojové vydání: tag `dev-*` nebo ruční spuštění ([`debug-release.yml`](../.github/workflows/debug-release.yml)) sestaví perzistentně podepsané debug APK (`cz.ingelingo.app.debug`) a vydá GitHub Pre-release.
- **Auto-updater a tichá synchronizace odpovědí:** Při startu (a ručně v Nastavení) produkční build kontroluje `releases/latest`, zatímco debug build kontroluje nejnovější `dev-*` Pre-release (`VersionComparator.isNewerDev`), a aplikace si volitelně tiše stahuje aktualizovaný `answer_overrides.json` z repozitáře.

---

## 10. Fázování vývoje (Roadmapa)

1. **Fáze 0 – Repozitář, CI/CD, 3D hora a auto-updater *(HOTOVO v0.6.0)*:**
   - Identifikátor `cz.ingelingo.app` + izolovaný `cz.ingelingo.app.debug`, podpisové klíče, `.gitignore`, GitHub Actions workflow, auto-updater přes GitHub Releases, levé rozbalovací menu, světlý režim.
   - Kompletní 3D low-poly hora (`ingelingo_mountain.glb`) se 16 stany, 64 vlajkami, tunelem, dřevěnou lávkou, horolezeckými očky, 2 režimy kamery a unit validačními testy modelu.
2. **Fáze 1 – Nový výukový engine, klikatelný lexikon, feedback/AI rozhodčí a přepracovaná Lekce 1 *(HOTOVO v0.7.0)*:**
   - Rozšíření JSON schématu a modelů o všech 12 typů kroků, šablonový matcher `(a|b)` / `[volitelné]`, centrální `lexicon.json` s progresivní morfologickou tabulkou a `answer_overrides.json` s tichou synchronizací.
   - Room migrace pro stavy Bronz/Stříbro/Zlato u vlajek A–D i stanů E, 3 karabinky, přísné hodnocení přehlásek, měkký cooldown (s přeškrtnutým XP a popupem), dlouhé odrolení zlatých stanů (s vizuálním prosvítáním stříbrné na 3D hoře a bannerem), údržbový test, test-out pro další stan na řadě, Bivak (zmrazení streaku) a horolezecké hodnosti.
   - Anonymní odesílání zpětné vazby a chyb na pozadí přes Google Formulář (`docs/GOOGLE_FORM_GITHUB_BRIDGE.md`) s offline frontou v Room, 2-krokovým ručním uznáním silou chráněným 5s `CountdownConfirmDialog` a volitelným Cloudflare Workerem pro real-time AI rozhodčího (`/judge-answer`); souběžně lokální PC Content Editor (`tools/content-editor/`) a Debug Pre-release pipeline (`debug-release.yml`).
   - Kompletní přepracování a odladění **Lekce 1** podle [`docs/AI_LESSON_AUTHORING_GUIDE.md`](AI_LESSON_AUTHORING_GUIDE.md) jako vzorového etalonu kurzu, včetně **3× rozšířených poolů (1 242 unikátních ID)**, přísných pravidel pro `SPEAKING` (bez editace textu, 3 pokusy před Přeskočit, bez měst/firem/českých jmen) a **řízené náhodnosti (`SessionGenerator`)** s perzistentním shuffle-bagem v Room (`exercise_history`, `MIGRATION_3_4`), anti-streak plánovačem, vyvažováním indexů MC a interními bankami distraktorů/dvojic/dlaždic.
3. **Fáze 2 – Obsah A1 (L2–L10) a drilovací moduly *(další krok)*:**
   - Postupná tvorba **Lekcí 2–10** (vždy podle autorizačního manuálu a s průběžným doplňováním `lexicon.json`).
   - *Dril silných sloves* (`Silná slovesa.pdf`), samostatná větev *Odborná lexika*, ruční Export/Import zálohy progresu.
4. **Fáze 3 – Obsah A2 (L11–L16) a zkoušková příprava:**
   - Postupná tvorba **Lekcí 11–16** (A2) včetně souhrnných čtení a řízených slohů.
   - Modul *Sloh a Ústní příprava* (offline šablony, řízené skládání, kartičky *Sprechen A2* + volitelné Gemini API hodnocení s vlastním klíčem uživatele).
