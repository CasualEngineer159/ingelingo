# IngeLingo – Manuál pro AI tvorbu lekcí (Authoring Guide)

Tento dokument je závazný metodický a technický návod pro AI při postupném vytváření obsahu jednotlivých lekcí (`lesson_01.json` … `lesson_16.json`), rozšiřování centrálního lexikonu (`lexicon.json`) a aktualizaci katalogu (`catalog.json`).

---

## 1. Zdrojové podklady a autorskoprávní pravidla

### 1.1 Jak pracovat se složkou `.src-de/`
Před tvorbou konkrétní lekce `L_X` prostuduj lokální podklady v `.src-de/`:
1. **Učebnice (`Daf_im_Unternehmen_A1.pdf` pro L1–L10, `Daf-im-Unternehmen-A2.pdf` pro L11–L16):**
   - Zaměř se primárně na závěrečnou sekci lekce **Grammatik im Überblick** (přesný přehled probíraných jevů a tabulek) a na hlavní komunikační situace / profesní prostředí lekce.
2. **Slovníčky (`A1 Wortschatz L 1 - 10 N - Č.pdf`, `A2 Wortschatz L 11 - 20 N-Č.pdf`):**
   - Vyber z nich **40–55 aktivně procvičovaných slov/frází** pro danou lekci:
     - **20–30 jádrových slov/frází** do Vlajky A (klíčové stavební kameny lekce),
     - **15–25 rozšiřujících slov/frází** vkládaných organicky do gramatických bloků Vlajek B–D.
3. **Seznam sloves (`Silná slovesa.pdf`):**
   - Kontroluj správné tvary 2. osoby přít. času, préterita, *Partizip II* a pomocného slovesa (`haben`/`sein`) u každého silného či smíšeného slovesa použitého v lekci nebo zapsaného do `lexicon.json`.

### 1.2 Autorskoprávní a bezpečnostní červené linie
- **Zákaz přebírání textů z učebnic:** Do JSON souborů, příkladů, čtecích textů ani dialogů je **přísně zakázáno** doslovně kopírovat věty, články, e-maily nebo zadání z učebnic *DaF im Unternehmen* (Ernst Klett Sprachen).
- **100 % autorské věty:** Všechny věty, dialogy i čtecí texty musíš vymyslet nově – ideálně v reálném strojírenském, univerzitním (ČVUT) nebo firemním kontextu (konstrukční kancelář, výroba, zkušebna, pracovní cesty, kolegové).
- **Ochrana Gitu a APK:** Soubory z `.src-de/` se nesmí nikdy přidat do Gitu, zmiňovat svými cestami v uživatelském UI ani kopírovat do `app/src/main/assets/`.

---

## 2. Didaktické zásady pro autora obsahu

Při psaní každé vlajky aplikuj 5 principů vědy o učení:

1. **Aktivní vybavování (*Retrieval Practice*):**
   - Karta `VOCAB_INTRO` nebo `GRAMMAR_INTRO` má mít stručný výklad/tabulku a **hned** po ní musí následovat cvičení, které tutéž věc ověří v paměti. Nikdy neskládej více intro karet slepě za sebou bez procvičení.
2. **Rozpoznávání vzorců (*Noticing Patterns*):**
   - V `GRAMMAR_INTRO` nejprve ukaž 2–3 kontrastní německé věty se zvýrazněným vzorcem (např. pozice slovesa, koncovky `-e/-st/-t/-en`), až pod nimi shrň krátké české pravidlo a tabulku.
   - Každé cvičení musí mít výstižné české vysvětlení (`explanationCs`), které při chybě ukáže **proč** je správná odpověď správně.
3. **Zóna nejbližšího vývoje (ZPD) a pravidlo +1:**
   - Do gramatických vlajek B–D vkládej nová rozšiřující slovíčka **po jednom novém slově ve známé větě** (ze starších lekcí nebo z Vlajky A). Tato nová slova vždy uveď v poli `newWordIds`, aby je UI mohlo fialově zvýraznit.
   - Obtížnost napříč kroky průchodu musí plynule gradovat (rozpoznání → řízené doplnění / skládání → samostatný překlad / poslech / převod).
4. **Rozložené opakování a prokládání (*Spaced Repetition & Interleaving*):**
   - V každé lekci od L2 výše zařaď do **Stříbrného průchodu vlajek (~20 %)** a do **Stanu E (20–25 %)** úlohy, které míchají nové jevy se staršími lekcemi (typicky slovesné tvary, členy, předložky, slovosled).
5. **Komunikativní kompetence:**
   - Neomezuj lekci jen na izolovaná slovíčka; od začátku propojuj věty do realistických pracovních situací (seznámení v dílně, zadání rozměrů, domluva termínu, objednávka materiálu, služební cesta).

---

## 3. Kanonická mapa lekcí (L1–L16) a odemykání lexikonu

Každá lekce má pevně **4 vlajky (`A`–`D`) + 1 stan (`E`)**:
- **Vlajka A:** vždy *Slovní zásoba a fráze lekce*.
- **Vlajky B, C, D:** 3 gramatické bloky podle sekce *Grammatik im Überblick* dané lekce (přesné rozdělení každé lekce L1–L16 je závazně uvedeno v sekci 5.1 dokumentu [`docs/REQUIREMENTS.md`](REQUIREMENTS.md)).
- **Stan E:** závěrečný souhrnný test lekce bez možnosti klikatelně překládat.

### 3.1 Progresivní odemykání morfologických tabulek v `lexicon.json`
Aby student v L1 po kliknutí na podstatné jméno nebo sloveso neviděl zmatek z 3. pádu či préterita, každá položka morfologické tabulky v `lexicon.json` nese práh `minLesson`:

| `minLesson` | Odemykané gramatické údaje při tap-to-translate |
|---|---|
| `1` | Základní tvar + český překlad + (u probraných sloves prézens `ich / du / er,sie / Sie`) |
| `2` | Určitý člen (`der/die/das`) + tvar množného čísla + kompletní prézens pravidelných sloves |
| `3` | Tvar ve 4. pádě (*Akkusativ* – např. `den` u mužského rodu) |
| `5` | Préteritum `haben` (`hatte`) / `sein` (`war`) + modální slovesa v prézentu |
| `7` | Odlučitelnost předpony (`trennbar`) + tvary *Imperativu* |
| `8` | *Perfekt* se slovesem `sein` (`ist gefahren`) |
| `9` | *Perfekt* všech ostatních sloves (`hat gemacht`) |
| `10` | Préteritum modálních sloves (`konnte`, `musste`…) |
| `11` | Tvar ve 3. pádě (*Dativ*) a příslušná dativní vazba u slovesa |
| `12` | Pádová vazba *Wechselpräpositionen* (`Wohin? Akk. / Wo? Dat.`) |
| `13` | *Präteritum* silných, pravidelných i smíšených sloves + upozornění na `n-Deklination` |

---

## 4. Přesné rozpočty kroků a složení průchodů

Jeden průchod vlajkou má cílit na **~12–15 minut**, celý stan na **~15–20 minut**, přičemž všechny 3 průchody a stan dohromady představují **několik hodin** poctivého tréninku.

### 4.1 Vlajka A – Slovní zásoba a fráze (20–30 jádrových slov/frází)

| Úroveň (`passNumber`) | Počet kroků | Struktura a povinné složení | Karabinky & překlad |
|---|---|---|---|
| **1 – Bronz** (`BRONZE`) | **22–26 kroků** (z toho 3–4× `VOCAB_INTRO` s mikrofonním nácvikem + 18–22 ostrých úloh + volitelně **1–2× `SPEAKING`**) | Prvních **15–20** nejzásadnějších slov/frází rozdělených po dávkách **4–5 slovíček** v `VOCAB_INTRO`. Po každé dávce hned 4–6 lehkých/středních cvičení (`MATCHING_PAIRS`, `MULTIPLE_CHOICE`, `LISTENING`, jednoduchý `TILE_BUILDER`) a bezstresové `SPEAKING` (bez editace textu; Přeskočit se odemkne po 3 pokusech). | 3 karabinky (intro karty ani `SPEAKING` neberou karabinku), tap-to-translate ON, přehlásky žluté varování |
| **2 – Stříbro** (`SILVER`) | **20–24 kroků** (max. 1–2× kompaktní `VOCAB_INTRO` + 18–21 ostrých úloh + **1–2× `SPEAKING`**) | Stručné připomenutí + zbývajících **5–10** jádrových slov/frází lekce. Převaha aktivního psaní (`FILL_IN_BLANK`, `TRANSLATION` DE↔CS, `LISTENING` diktát) + procvičení výslovnosti (`SPEAKING`). **Od L2 výše ~20 % úloh (4–5 ks) míchá slovíčka ze starších lekcí.** | 3 karabinky (`SPEAKING` bez ztráty), tap-to-translate ON, přehlásky žluté varování |
| **3 – Zlato** (`GOLD`) | **20–24 kroků** (0 intro karet, vč. **1–2× `SPEAKING`**) | Bez úvodních karet. Zkoušková přesnost: převážně `TRANSLATION` (CS→DE), `FILL_IN_BLANK` v delších kontextových větách, `LISTENING`, 1 mini `READING_COMPREHENSION`, **1–2× `SPEAKING`** (bez ztráty karabinek; Přeskočit po 3 pokusech). | 3 karabinky (`SPEAKING` bez ztráty), tap-to-translate ON, přehlásky = **plná chyba** |

### 4.2 Vlajky B, C, D – Gramatické bloky (*Grammatik im Überblick*)

Během vlajek B–D každé lekce organicky uveď **15–25 rozšiřujících slovíček** z téže lekce (cca 5–8 nových slovíček na jednu vlajku, označených přes `newWordIds`, vždy max. 1 nové slovo ve větě).

| Úroveň (`passNumber`) | Počet kroků | Struktura a povinné složení | Karabinky & překlad |
|---|---|---|---|
| **1 – Bronz** (`BRONZE`) | **22–26 kroků** (2–4× `GRAMMAR_INTRO` + 18–22 ostrých úloh + volitelně **1–2× `SPEAKING`**) | Gramatický blok rozděl na 2–4 mikro-pravidla (`GRAMMAR_INTRO` se vzorcem, tabulkou a 1–2 zahřívacími kroky zdarma). Mezi nimi postupné procvičování: nejprve `MULTIPLE_CHOICE` a `TILE_BUILDER`, postupně `FILL_IN_BLANK`, `TRANSLATION` DE→CS a `SPEAKING` (bez ztráty karabinek). | 3 karabinky (intro ani `SPEAKING` bez ztráty), tap-to-translate ON, přehlásky žluté varování |
| **2 – Stříbro** (`SILVER`) | **20–24 kroků** (1× souhrnné `GRAMMAR_INTRO` + 18–22 ostrých úloh + **1–2× `SPEAKING`**) | Na začátku 1 kompaktní připomenutí pravidla. Následují aktivní psané úlohy (`FILL_IN_BLANK`, `TRANSLATION`, `TENSE_TRANSFORM` u slovesných lekcí, `TILE_BUILDER`, `LISTENING`) se zavedením zbývajících rozšiřujících slovíček + `SPEAKING`. **~20 % úloh (4–5 ks) vrací předchozí gramatické bloky/lekce.** | 3 karabinky (`SPEAKING` bez ztráty), tap-to-translate ON, přehlásky žluté varování |
| **3 – Zlato** (`GOLD`) | **20–25 kroků** (0 intro karet, vč. **1–2× `SPEAKING`**) | Bez taháku. Komplexní věty kombinující gramatiku vlajky se staršími jevy: ostré překlady `CS_TO_DE`, `FILL_IN_BLANK` na více jevů, `READING_COMPREHENSION`, `SENTENCE_ORDER`, `LISTENING` a **1–2× `SPEAKING`** (bez ztráty karabinek; Přeskočit po 3 pokusech). | 3 karabinky (`SPEAKING` bez ztráty), tap-to-translate ON, přehlásky = **plná chyba** |

### 4.3 Stan E – Závěrečný opakovací test lekce (bez překladu)

| Úroveň (`passNumber`) | Počet kroků | Složení |
|---|---|---|
| **1 – Bronzový stan** | **25–28 úloh** | **75–80 % aktuální lekce** (rovnoměrně A, B, C, D) + **20–25 % kumulativní mix** předchozích lekcí (od L2). Prověřuje pevné základy před odemčením další lekce. |
| **2 – Stříbrný stan** | **26–30 úloh** | Stejný poměr 75–80 % / 20–25 %. Povinně obsahuje minimálně **1× `READING_COMPREHENSION`** (otázky nebo doplňování slov z nabídky), **1× `SENTENCE_ORDER`**, `LISTENING` a od **L4 výše** také **1× krátký řízený sloh** (20–40 slov – typicky `TRANSLATION` / skládání zadané situace). |
| **3 – Zlatý stan** | **28–30 úloh** | Nejnáročnější zkoušková simulace lekce (75–80 % / 20–25 %). Obsahuje souvislý text s porozuměním i doplňováním slov (*cloze*), řazení vět, přísné překlady `CS_TO_DE`, poslech, převody časů a od L4 krátký sloh. |

*Všech 3 úrovní stanu platí: 3 karabinky, žádný tap-to-translate, přísné vyhodnocení včetně přehlásek.*

### 4.4 Doplňkové sady v každé lekci (`maintenancePool` a `testOutExercises`)
- **`maintenancePool` (10–12 úloh):** Reprezentativní mix klíčové slovní zásoby a všech 3 gramatických bloků lekce pro **údržbový test odroleného zlatého stanu** (~5–8 min, bez překladu, 3 karabinky).
- **`testOutExercises` (18–22 úloh):** Reprezentativní průřez celou lekcí pro přeskočení lekce (**test-out**, při úspěchu odemkne Bronz celé lekce; bez překladu, 3 karabinky).

---

## 5. Specifikace cílového JSON schématu

### 5.1 Konvence stabilních ID (NIKDY neměnit po vydání!)
Room databáze ukládá postup a frontu chyb SRS pod těmito řetězci. Jakmile je lekce vydána v APK, existující ID se nesmí přejmenovat ani smazat:
- Lekce: `lesson_01` … `lesson_16`
- Uzly: `l01_a` … `l01_e` (obecně `lXX_a` … `lXX_e`)
- Průchody vlajek a stanů: `passNumber` = `1` (`BRONZE`), `2` (`SILVER`), `3` (`GOLD`)
- Kroky v průchodech: `l01_a_b_s01` (Bronz), `l01_a_s_s01` (Stříbro), `l01_a_g_s01` (Zlato); analogicky pro `b`, `c`, `d`, `e`
- Kroky údržby odroleného stanu: `l01_maint_01` … `l01_maint_12`
- Kroky test-out: `l01_testout_01` … `l01_testout_20`
- Gramatické sekce v `grammar`: `l01_g_<tema>` (např. `l01_g_conjugation`, `l01_g_word_order`)
- Lexikonová hesla v `lexicon.json`: `lex_<lemma_ascii>` s rozlišením homonym (např. `lex_kommen`, `lex_der_name`, `lex_guten_tag`, `lex_sie_formal`, `lex_sie_she`)

### 5.2 Struktura souboru `lesson_XX.json`
```json
{
  "id": "lesson_01",
  "number": 1,
  "level": "A1",
  "titleDe": "Herzlich willkommen!",
  "titleCs": "Seznámení, povolání a země",
  "subchapters": [
    {
      "id": "l01_a",
      "code": "A",
      "titleDe": "Herzlich willkommen!",
      "titleCs": "Slovní zásoba a fráze: Seznámení a země",
      "focusCs": "Pozdravy, státy, povolání, abeceda a čísla 1–10",
      "passes": [
        {
          "passNumber": 1,
          "tier": "BRONZE",
          "titleCs": "Jádrová slovní zásoba a první fráze",
          "difficultyLabelCs": "Bronz · Základní osvojení",
          "xpReward": 40,
          "sessionSize": 22,
          "blockSizes": { "b1": 5, "b2": 5 },
          "steps": [ ]
        }
      ]
    }
  ],
  "maintenanceSessionSize": 12,
  "maintenancePool": [ ],
  "testOutSessionSize": 20,
  "testOutExercises": [ ],
  "grammar": [ ]
}
```
*(Pozn.: Slovní zásoba se primárně váže přes ID do centrálního `lexicon.json`; v `lesson_XX.json` lze volitelně držet `coreVocabIds` a `expandedVocabIds` pro přehled lekce v aplikaci.)*

### 5.3 Řízená náhodnost, 3× pooly a interní banky úloh
Aby se při opakování průchodu (např. po ztrátě karabinek) nehrály stejné otázky ani stejné pořadí odpovědí, každá cílová lekce využívá:
- **3× větší databázi cvičení:** Místo fixních 20–30 kroků drží každý průchod/pool cca **3× více unikátních cvičení** se stabilními ID, přičemž délku jedné relace řídí `blockSizes` (u Bronzu/Stříbra s pevnými intro kartami `VOCAB_INTRO`/`GRAMMAR_INTRO`, např. `"b1": 5, "b2": 5`) nebo `sessionSize` (u Zlata a stanu `E`) a `maintenanceSessionSize` / `testOutSessionSize` na úrovni lekce.
- **Perzistentní shuffle-bag + anti-streak (`SessionGenerator`):** Room databáze (`exercise_history`, verze 4 s `MIGRATION_3_4`) eviduje vidění položek (`seenCount`, `lastAttemptId`). Neviděné položky mají vždy přednost a položky z bezprostředně předchozího pokusu jdou na konec. Uvnitř relace anti-streak hlídá max. 2 stejné typy za sebou, odstup stejného `conceptTag` a vyvážené rozložení indexu správné odpovědi `0–3`.
- **Interní pooly a promíchání prvků:**
  - `conceptTag` *(volitelné)*: krátký tematický štítek pro anti-streak řazení (např. `verb_sein`, `w_woher`, `country_article`).
  - `extraDistractors` *(na `MULTIPLE_CHOICE`, `LISTENING(CHOICE)` i `ReadingQuestion`)*: zásobárna dalších nesprávných možností, ze kterých se při každém spuštění náhodně doplní 3 distraktory (nikdy nesmí obsahovat správnou odpověď).
  - `displayPairCount` *(na `MATCHING_PAIRS`)*: volitelný počet dvojic zobrazených v jedné relaci (z většího `pairs` poolu); levý i pravý sloupec se pokaždé míchají.
  - `extraDistractorTiles` *(na `TILE_BUILDER`)*: další chybné dlaždice losované ke složení věty (nikdy nesmí být samostatná `","`).
  - `extraWordBankDistractors` *(na `READING_COMPREHENSION` `CLOZE_BANK`)*: další slova do banky mimo `correctAnswersBySlot`.

**Kanonické hodnoty `xpReward` pro JSON lekcí:**
- Vlajky (`A–D`): Bronz `40`, Stříbro `50`, Zlato `60`
- Stany (`E`): Bronz `80`, Stříbro `100`, Zlato `120`
- Údržba odroleného stanu (`maintenancePool`): `50`
- Přeskočení lekce testem (`testOutExercises`): `80`
*(Snížení XP při měkkém cooldownu a bonus `+10 XP` za 0 ztracených karabinek počítá herní engine automaticky.)*

### 5.4 Specifikace všech 12 typů kroků (`steps[]`)

Každý objekt v `steps[]` má společné pole `"id"` a `"type"`. Dále rozlišujeme:

#### A) Didaktické karty (neberou karabinky)
1. **`VOCAB_INTRO`**
   - `titleCs`, `introNoteCs`
   - `vocabCards`: pole 4–5 objektů `{ "lexiconId": "lex_...", "germanDisplay": "der Maschinenbau", "czechDisplay": "strojírenství", "exampleDe": "...", "exampleCs": "..." }`
   - `warmupExercise` *(volitelné, bez ztráty karabinky)*: jednoduchý vnořený `MULTIPLE_CHOICE` nebo `MATCHING_PAIRS`
2. **`GRAMMAR_INTRO`**
   - `titleCs`, `grammarRefId`
   - `patternExamples`: pole 2–3 příkladů `{ "de": "Ich komme aus Tschechien.", "highlight": "komme", "cs": "Pocházím z Česka." }`
   - `ruleSummaryCs`: stručné jasné české vysvětlení pravidla
   - `table`: volitelně `{ "headers": [...], "rows": [[...]] }`
   - `warmupSteps`: pole 1–2 rychlých zahřívacích ověření (bez ztráty karabinky)

#### B) Hodnocená cvičení (berou karabinku při chybě)
Společná pole všech cvičení:
- `id`: unikátní stabilní ID kroku
- `type`: název typu cvičení
- `promptCs`: zadání v češtině
- `explanationCs`: krátké didaktické vysvětlení po odpovědi
- `grammarRefId`: odkaz do `grammar[]` (pro přímý proklik k tabulce)
- `newWordIds`: volitelné pole `["lex_..."]` pro fialové zvýraznění nově zavedeného slova ve větě (ZPD)
- `reviewFromLesson`: volitelné číslo lekce (např. `1`), pokud jde o kumulativní návrat starší látky

Specifická pole podle typu:
3. **`MULTIPLE_CHOICE`**: `promptDe` *(volitelné, klikatelné pro překlad)*, `options` (4 položky – neklikatelné pro překlad), `correctOptionIndex` (0–3).
4. **`FILL_IN_BLANK`**: `sentenceBeforeBlank`, `sentenceAfterBlank`, `blankHintCs`, `acceptableAnswers` (včetně správné velikosti písmen na začátku věty / u podstatných jmen).
5. **`TILE_BUILDER`**: `promptDe` *(volitelné)*, `tiles` (zamíchané dlaždice + 1–2 gramaticky smysluplné distraktory), `acceptableAnswers`.
6. **`TRANSLATION`**: `direction` (`"CS_TO_DE"` nebo `"DE_TO_CS"`), `sourceText` (německý text pro `DE_TO_CS` je klikatelný), `acceptableAnswers` (všechny přirozené varianty).
7. **`MATCHING_PAIRS`**: `pairs` (4–5 položek `{ "id": "p1", "left": "...", "right": "..." }`).
8. **`LISTENING`**: `audioTextDe` (přečte TTS `de-DE`, v zadání **skryté** před správným zodpovězením), `listeningMode` (`"DICTATION"` s `acceptableAnswers` nebo `"CHOICE"` s `options` + `correctOptionIndex`), `hintPromptCs`.
9. **`READING_COMPREHENSION`**:
   - `readingTitleDe`, `readingTextDe` (klikatelný text na vlajkách, neklikatelný ve stanu),
   - `subMode`: `"QUESTIONS"` nebo `"CLOZE_BANK"`,
   - pro `"QUESTIONS"`: `questions` (pole 2–4 podotázek s `questionDe`/`questionCs`, `options`, `correctOptionIndex`),
   - pro `"CLOZE_BANK"`: `clozeSegments` (text s očíslovanými mezerami `{{1}}`, `{{2}}`), `wordBank` (nabízená slova + 1–2 distraktory), `correctAnswersBySlot`.
10. **`SENTENCE_ORDER`**: `contextCs` (např. „Seřaď věty e-mailu od pozdravu po podpis.“), `scrambledSentences` (4–6 vět, s textem klikatelným na vlajkách), `correctOrderIndices` (např. `[2, 0, 3, 1]`).
11. **`TENSE_TRANSFORM`**: `sourceDe` (klikatelný na vlajkách), `targetInstructionCs` (např. „Převeď větu do perfekta.“), `acceptableAnswers`.
12. **`SPEAKING`**: `targetSentenceDe`, `promptCs`, `acceptableVariants` *(přípustné drobné varianty rozpoznání STT)*, **`speakingFallback`** *(vnořené záložní cvičení pro konzistenci schématu)*. V UI je `SPEAKING` **vždy bez ztráty karabinek** (žádná penalizace ani zápis do SRS), používá **výhradně rozpoznávání hlasu `de-DE` bez editovatelného textového pole** a tlačítko **„Přeskočit“** se odemkne až po **3 neúspěšných pokusech** (nebo hned při nedostupném STT / zamítnutém mikrofonu). Nasazuje se v Bronzu, Stříbře i Zlatě vlajek `A–D` (nikoliv ve stanu `E` či `testOutExercises`).
    - **Zákaz měst, firem a českých jmen ve `SPEAKING`:** Do `targetSentenceDe` ani `acceptableVariants` **nikdy** nedávej názvy měst (*Prag, Brünn, Wien, München, Linz…*), firem/institucí (*TechMech, VltavaCAD, ČVUT…*) ani česká jména (*Tomáš, Novák, Dvořák…*), se kterými si německé STT `de-DE` hůře poradí. Používej jen čisté německé věty nebo běžná německá jména (*Anna, Stefan, Weber, Lukas, König, Huber, Laura, Keller*).
    *(Pozn.: Na kartách `VOCAB_INTRO` je navíc mikrofonní tlačítko přímo u každého slovíčka pro dobrovolný nácvik výslovnosti bez ztráty karabinek.)*

### 5.5 Konkrétní JSON ukázky vybraných typů

#### `VOCAB_INTRO` & `GRAMMAR_INTRO`
```json
{
  "id": "l01_a_b_s01",
  "type": "VOCAB_INTRO",
  "titleCs": "Nová slovíčka (1/4): Základní pozdravy a přivítání",
  "introNoteCs": "Prohlédni si 4 základní výrazy a poslechni si jejich výslovnost. Hned potom si je procvičíš.",
  "vocabCards": [
    {
      "lexiconId": "lex_guten_tag",
      "germanDisplay": "Guten Tag!",
      "czechDisplay": "Dobrý den!",
      "exampleDe": "Guten Tag, Herr Novák.",
      "exampleCs": "Dobrý den, pane Nováku."
    },
    {
      "lexiconId": "lex_hallo",
      "germanDisplay": "Hallo!",
      "czechDisplay": "Ahoj! (neformálně)",
      "exampleDe": "Hallo, ich bin Petra.",
      "exampleCs": "Ahoj, jsem Petra."
    }
  ]
}
```

```json
{
  "id": "l01_b_b_s01",
  "type": "GRAMMAR_INTRO",
  "titleCs": "Vzor: Koncovky sloves v jednotném čísle",
  "grammarRefId": "l01_g_conjugation",
  "patternExamples": [
    { "de": "Ich komme aus Prag.", "highlight": "komme", "cs": "Pocházím z Prahy." },
    { "de": "Du kommst aus Brünn.", "highlight": "kommst", "cs": "Pocházíš z Brna." },
    { "de": "Sie kommen aus München.", "highlight": "kommen", "cs": "Vy pocházíte z Mnichova." }
  ],
  "ruleSummaryCs": "U pravidelných sloves odtrhni od infinitivu koncovku -en (komm|en) a připoj koncovku podle osoby: ich -e, du -st, er/sie -t, Sie (vykání) -en.",
  "table": {
    "headers": ["Osoba", "Koncovka", "kommen (přicházet/pocházet)"],
    "rows": [
      ["ich", "-e", "ich komme"],
      ["du", "-st", "du kommst"],
      ["er / sie", "-t", "er / sie kommt"],
      ["Sie (vykání)", "-en", "Sie kommen"]
    ]
  },
  "warmupSteps": [
    {
      "id": "l01_b_b_s01_w1",
      "type": "MULTIPLE_CHOICE",
      "promptCs": "Zahřívací ověření (bez ztráty karabinky): Vyber správný tvar pro „du“.",
      "options": ["du arbeite", "du arbeitest", "du arbeitet", "du arbeiten"],
      "correctOptionIndex": 1,
      "explanationCs": "Kmen arbeit- končí na -t, proto se pro snadnější výslovnost vkládá -e-: du arbeitest.",
      "grammarRefId": "l01_g_conjugation"
    }
  ]
}
```

#### `READING_COMPREHENSION`, `SENTENCE_ORDER`, `TENSE_TRANSFORM`, `SPEAKING`
```json
{
  "id": "l03_e_s_s18",
  "type": "READING_COMPREHENSION",
  "subMode": "CLOZE_BANK",
  "promptCs": "Doplň nabízená slova do krátkého firemního e-mailu.",
  "readingTitleDe": "Bestellung für das Konstruktionsbüro",
  "readingTextDe": "Guten Tag, Frau König, wir brauchen {{1}} neuen Drucker und zwei {{2}} für das Labor. {{3}} Sie ein Angebot?",
  "wordBank": ["einen", "Monitore", "Haben", "eine", "Monitor"],
  "correctAnswersBySlot": {
    "1": "einen",
    "2": "Monitore",
    "3": "Haben"
  },
  "explanationCs": "Drucker je mužského rodu ve 4. pádě (einen), zwei žádá množné číslo (Monitore) a otázka začíná slovesem (Haben).",
  "grammarRefId": "l03_g_akkusativ"
}
```

```json
{
  "id": "l08_d_g_s19",
  "type": "TENSE_TRANSFORM",
  "promptCs": "Převeď větu z přítomného času do perfekta.",
  "sourceDe": "Der Techniker fährt heute nach Dresden.",
  "targetInstructionCs": "Použij perfektum se správným pomocným slovesem.",
  "acceptableAnswers": [
    "Der Techniker ist heute nach Dresden gefahren",
    "Der Techniker ist heute nach Dresden gefahren."
  ],
  "explanationCs": "Sloveso fahren vyjadřuje pohyb z místa na místo, proto tvoří perfektum s pomocným slovesem sein: ist ... gefahren.",
  "grammarRefId": "l08_g_perfekt_sein"
}
```

```json
{
  "id": "l01_d_g_s21",
  "type": "SPEAKING",
  "promptCs": "Zeptej se kolegy formálně (vykání), odkud pochází.",
  "targetSentenceDe": "Woher kommen Sie?",
  "acceptableVariants": ["Woher kommen Sie", "Woher kommen Sie bitte"],
  "explanationCs": "Ve W-otázce s vykáním stojí tázací slovo Woher na 1. místě, sloveso kommen na 2. místě.",
  "grammarRefId": "l01_g_questions",
  "speakingFallback": {
    "id": "l01_d_g_s21_fb",
    "type": "LISTENING",
    "listeningMode": "DICTATION",
    "hintPromptCs": "Náhradní poslechová úloha: Poslechni si otázku a přesně ji napiš.",
    "audioTextDe": "Woher kommen Sie?",
    "acceptableAnswers": ["Woher kommen Sie?", "Woher kommen Sie"],
    "explanationCs": "Woher znamená odkud, vykání Sie vyžaduje tvar kommen.",
    "grammarRefId": "l01_g_questions"
  }
}
```

### 5.6 Struktura centrálního souboru `lexicon.json`
```json
{
  "version": 1,
  "entries": [
    {
      "id": "lex_kommen",
      "lemma": "kommen",
      "partOfSpeech": "verb",
      "translationCs": "přicházet, pocházet",
      "introducedInLesson": 1,
      "surfaceForms": ["kommen", "komme", "kommst", "kommt", "kam", "kamen", "gekommen"],
      "morphology": [
        { "minLesson": 1, "labelCs": "Přítomný čas", "value": "ich komme · du kommst · er/sie kommt · Sie kommen" },
        { "minLesson": 2, "labelCs": "Množné číslo (přít.)", "value": "wir kommen · ihr kommt · sie kommen" },
        { "minLesson": 8, "labelCs": "Perfektum (sein)", "value": "ist gekommen" },
        { "minLesson": 13, "labelCs": "Präteritum", "value": "kam (er/sie kam, sie kamen)" }
      ]
    },
    {
      "id": "lex_der_drucker",
      "lemma": "Drucker",
      "article": "der",
      "plural": "die Drucker",
      "partOfSpeech": "noun",
      "translationCs": "tiskárna",
      "introducedInLesson": 3,
      "surfaceForms": ["Drucker", "Druckers", "Druckern"],
      "morphology": [
        { "minLesson": 2, "labelCs": "1. pád (Nominativ)", "value": "der Drucker / mn. č. die Drucker" },
        { "minLesson": 3, "labelCs": "4. pád (Akkusativ)", "value": "den Drucker / einen Drucker" },
        { "minLesson": 11, "labelCs": "3. pád (Dativ)", "value": "dem Drucker / mn. č. den Druckern" }
      ]
    }
  ]
}
```

### 5.7 Šablonová syntaxe variant a `answer_overrides.json`

Aby `acceptableAnswers` v `lesson_XX.json` neobsahovala desítky téměř identických vět, podporuje `AnswerEvaluator` dvě úsporné konstrukce (lze je kombinovat se standardními prostými řetězci):
- **`(a|b|c)`** – povinný výběr jedné z variant oddělených svislítkem `|` (např. synonymum nebo platná předložka).
- **`[volitelné]`** – nepovinné slovo či fráze v hranatých závorkách (evaluátor automaticky vygeneruje variantu s ním i bez něj).

**Příklad šablony v `acceptableAnswers`:**
```json
{
  "acceptableAnswers": [
    "[(Dobrý den|Ahoj),] (jmenuji se|moje jméno je) Lukas",
    "Ich arbeite [heute] (in Prag|in Brünn)"
  ]
}
```
*(Pozn.: V praxi šablony šetří prostor zejména u překladů `CS_TO_DE` / `DE_TO_CS` s volitelným zájmenem `[já]`, oslovením nebo synonymy. Všechny větve uvnitř `(…|…)` musí být gramaticky správné s okolním textem!)*

**Centrální vrstva `answer_overrides.json`:**
Nově schválené správné odpovědi od uživatelů se **nepřepisují přímo do vydaných lekcí**, ale ukládají se centrálně do `app/src/main/assets/content/answer_overrides.json` (který si aplikace umí i tiše stahovat z GitHubu):
```json
{
  "version": 1,
  "updatedAt": "2026-12-13",
  "overrides": {
    "l01_a_s_s07": [
      "Mein Name ist Marek",
      "Ich heiße Marek"
    ],
    "l01_c_g_s14": [
      "Woher kommen Sie [bitte]?"
    ]
  }
}
```

---

## 6. Pravidla kvality úloh a vyhodnocování

1. **Všechny přijatelné varianty v `acceptableAnswers`:**
   - U překladů (`TRANSLATION`) uveď všechny přirozené varianty (např. *„(Jmenuji se|Moje jméno je) …“*; u `CS_TO_DE` i alternativní platný slovosled s příslovečným určením na 1. místě). Používej šablonovou syntaxi `(a|b)` a `[volitelné]`, ale dávej pozor, aby každá kombinace z ní vzniklá dávala přesný gramatický smysl.
   - **Nikdy** do `acceptableAnswers` nepiš náhradní zápisy `ae/oe/ue/ss` místo `ä/ö/ü/ß` – jejich rozlišení („Skoro správně“ v Bronzu/Stříbře vs. chyba ve Zlatě/stanu) řeší centrálně `AnswerEvaluator`.
2. **Chytré distraktory (ne náhodná nesmyslná slova):**
   - Každý distraktor v `MULTIPLE_CHOICE` nebo `TILE_BUILDER` musí mířit na reálnou chybu českých studentů: záměna `ich/du/Sie`, špatné místo slovesa v oznamovací vs. vedlejší větě, chybný rod podstatného jména, záměna `haben/sein` v perfektu, záměna `wenn/als`.
3. **Neprozrazovat odpověď přes klikatelný překlad:**
   - V `FILL_IN_BLANK` nech hledaný výraz výhradně v mezeře (`sentenceBeforeBlank` / `sentenceAfterBlank`), nikdy ho neopakuj v nápovědě `blankHintCs` německy.
   - U `TENSE_TRANSFORM` v cílové lekci `Perfekt`/`Präteritum` má `sourceDe` jen tvar přítomný – kliknutí na sloveso tak v L8 může ukázat tabulku jen pokud už je probrána v této lekci, jinak v nápovědě nezobrazuj přímo hotovou větu zadání.
4. **Konzistence interpunkce a velikosti písmen:**
   - Podstatná jména v němčině vždy s velkým počátečním písmenem.
   - Zájmeno `Sie` (vykání) vždy s velkým `S` na rozdíl od `sie` (ona / oni).
5. **Zpracování uživatelských hlášení (`answer-report` z GitHub Issues):**
   - Každé hlášení sporné odpovědi z aplikace dorazí jako GitHub Issue se štítkem `answer-report` a strojově čitelným JSON blokem (`exerciseId`, `prompt`, `expectedAnswers`, `userInput`, `aiJudgeVerdict`, `manualOverrideUsed`).
   - Při zpracování hlášení AI nejprve **přísně posoudí `userInput` optikou zkoušky FS ČVUT** (velikost písmen podstatných jmen, správné koncovky, členy, slovosled, přehlásky/ostré `ß`).
   - Pokud je odpověď gramaticky i významově správná a odpovídá zadání, AI ji doplní **výhradně pod příslušné `exerciseId` v `answer_overrides.json`** (nebo jako šablonu), **nikdy nemění existující `id` v `lesson_XX.json`**, zvedne `version` / `updatedAt` a spustí `.\gradlew.bat testDebugUnitTest`. Pokud byla odpověď uživatelem chybná (např. chybějící přehláska nebo špatná koncovka), Issue se uzavře s vysvětlením a do `answer_overrides.json` se nepřidá.

---

## 7. Validační checklist pro AI (Definition of Done)

Před označením nově vygenerované lekce `lesson_XX.json` za hotovou ověř všechny následující body:

1. **Autorskoprávní čistota:** Žádná věta, text ani cvičení nepochází doslovně ze skenů/PDF v `.src-de/` a žádný podklad z `.src-de/` nebyl zkopírován mimo `.src-de/`.
2. **Shoda s mapou kurzu:** Vlajka `A` pokrývá slovní zásobu lekce (20–30 jádrových položek), vlajky `B`, `C`, `D` odpovídají přesně třem gramatickým blokům z sekce 5.1 [`docs/REQUIREMENTS.md`](REQUIREMENTS.md), během `B–D` je zapojeno 15–25 rozšiřujících slovíček (s `newWordIds`).
3. **Splněné rozpočty relací a 3× velikost poolů:**
   - Efektivní délka jedné relace (`intros + sum(blockSizes)` u Bronzu/Stříbra nebo `sessionSize` u Zlata a stanu `E`) spadá pro `A–D` do **20–26 kroků** a pro `E` do **25–30 úloh** (se 75–80 % aktuální lekce a 20–25 % kumulativního opakování od L2; ve Stříbře a Zlatě stanu `E` nechybí `READING_COMPREHENSION`, `SENTENCE_ORDER`, `LISTENING` a od L4 řízený mini-sloh).
   - Pool pro každou úroveň (`steps`, `maintenancePool` pro `maintenanceSessionSize` 10–12, `testOutExercises` pro `testOutSessionSize` 18–22) má optimálně **~3× velikost relace** s unikátními ID a interními pooly (`extraDistractors`, `displayPairCount`, `extraDistractorTiles`, `extraWordBankDistractors`).
4. **100 % pokrytí `lexicon.json`:** Každé německé slovo použité v textech zadání, příkladech, čtecích textech a řazení vět lekce má své lemma a odpovídající `surfaceForms` v `app/src/main/assets/content/lexicon.json` se správným `minLesson`.
5. **Integrita ID, odkazů a pravidel `SPEAKING`:** Všechna ID jsou globálně unikátní, dodržují konvenci `lXX_...`, každý krok cvičení má platné `grammarRefId` existující v `grammar[]` a každá úloha `SPEAKING` má kompletní `speakingFallback` i čistou větu **bez měst, firem a českých jmen**.
6. **Aktualizace `catalog.json` a průchod validátory:** U dané lekce je nastaveno `"assetFile": "lesson_XX.json"` a `"available": true`; před odevzdáním projdou bez chyb jak Android testy (`.\gradlew.bat testDebugUnitTest`), tak validátor PC editoru (`python -m unittest discover -s tools/content-editor -p "test_*.py" -v`).
7. **Automatické testy:** Spusť `.\gradlew.bat testDebugUnitTest` (včetně validačních testů obsahu, JSON parsování a pokrytí lexikonu) a ověř `BUILD SUCCESSFUL` bez jediné chyby.
