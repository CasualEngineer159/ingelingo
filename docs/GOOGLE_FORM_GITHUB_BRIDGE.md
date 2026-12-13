# Propojení Google Formuláře s GitHub Issues (bez přihlašování uživatelů)

Aplikace IngeLingo posílá uživatelská hlášení anonymně a bez přihlašování přímo do tohoto Google Formuláře (`formResponse`):
- **Popis:** `entry.1259707156`
- **JSON:** `entry.1724688073`
- **Log:** `entry.1488453809`

Aby ti nová hlášení rovnou chodila nejen do Google Tabulky, ale i jako přehledná **GitHub Issues** do repozitáře `CasualEngineer159/ingelingo`, proveď tyto 3 rychlé kroky:

---

## 1. Zkontroluj nastavení Google Formuláře (anonymní příjem)
V editoru formuláře otevři záložku **Nastavení** → **Odpovědi** a zkontroluj, že je **VYPNUTO** vše, co by vyžadovalo přihlášení či omezovalo odeslání:
- **Shromažďovat e-mailové adresy:** `Neshromažďovat`
- **Omezit na uživatele v organizaci / ČVUT:** `Vypnuto` (pokud se zobrazuje)
- **Omezit na 1 odpověď:** `Vypnuto` (**nutné!** Kdyby bylo zapnuté, anonymní HTTP POST z aplikace by Google odmítl požadavkem na přihlášení).

*(Žádné další úpravy samotného formuláře už dělat nemusíš – ID polí už jsou v aplikaci přesně napojená.)*

---

## 2. Propoj formulář s Google Tabulkou
1. V editoru formuláře přepni na záložku **Odpovědi**.
2. Klikni na **Odkaz na Tabulky** (*Vytvořit novou tabulku*) a otevři vzniklou Google Tabulku.

---

## 3. Volitelně: Automatické zakládání GitHub Issues přes Google Apps Script
Pokud chceš, aby každá nová odpověď automaticky založila GitHub Issue v `CasualEngineer159/ingelingo`:

1. Na GitHubu si vytvoř **Fine-grained Personal Access Token** (`https://github.com/settings/tokens?type=beta`):
   - **Repository access:** Only select repositories → `CasualEngineer159/ingelingo`
   - **Permissions → Repository permissions → Issues:** `Read and write`
2. V otevřené **Google Tabulce** klikni na **Rozšíření → Apps Script**.
3. Do editoru vlož následující skript a v **Nastavení projektu → Vlastnosti skriptu** (Script Properties) přidej vlastnost `GITHUB_TOKEN` s tvým tokenem:

```javascript
const GITHUB_REPO = 'CasualEngineer159/ingelingo';

function onFormSubmit(e) {
  const token = PropertiesService.getScriptProperties().getProperty('GITHUB_TOKEN');
  if (!token) throw new Error('Chybí Script Property GITHUB_TOKEN');

  // Pořadí sloupců v Tabulce: [0] Časová značka, [1] Popis, [2] JSON, [3] Log
  const values = e.values || [];
  const timestamp = values[0] || '';
  const popis = values[1] || '(bez popisu)';
  const jsonRaw = values[2] || '{}';
  const errorLog = values[3] || '';

  let parsed = {};
  try {
    parsed = JSON.parse(jsonRaw);
  } catch (_) {}

  const reportType = parsed.reportType === 'answer-report' ? 'answer-report' : 'bug';
  const scope = parsed.exerciseId || parsed.lessonId || 'aplikace';
  const title = reportType === 'answer-report'
    ? `[Answer Report] ${scope}: ${popis.slice(0, 60)}`
    : `[Bug] ${scope}: ${popis.slice(0, 60)}`;

  let body = `### Popis uživatele\n${popis}\n\n`;
  body += `*Odesláno z aplikace: ${timestamp}*\n\n`;
  body += `### Diagnostická data (JSON pro AI)\n\`\`\`json\n${jsonRaw}\n\`\`\``;
  if (errorLog && errorLog !== '(bez chyb v logu)') {
    body += `\n\n### Log chyb / posledního pádu\n\`\`\`text\n${errorLog}\n\`\`\``;
  }

  const res = UrlFetchApp.fetch(`https://api.github.com/repos/${GITHUB_REPO}/issues`, {
    method: 'post',
    contentType: 'application/json',
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: 'application/vnd.github+json',
      'User-Agent': 'IngeLingo-FormBridge'
    },
    payload: JSON.stringify({
      title: title,
      body: body,
      labels: [reportType]
    }),
    muteHttpExceptions: true
  });

  if (res.getResponseCode() >= 300) {
    throw new Error(`GitHub API ${res.getResponseCode()}: ${res.getContentText()}`);
  }
}
```

4. V levém menu Apps Scriptu klikni na **Spouštěče (Triggers – ikona budíku)** → **+ Přidat spouštěč**:
   - **Funkce ke spuštění:** `onFormSubmit`
   - **Zdroj události:** `Z tabulky`
   - **Typ události:** `Při odeslání formuláře`
5. Ulož spouštěč a potvrď oprávnění. Od té chvíle každé kliknutí na *„Odeslat“* nebo *„Uznat odpověď silou“* v telefonu do pár sekund vytvoří strukturované GitHub Issue bez nutnosti přihlášení uživatele!
