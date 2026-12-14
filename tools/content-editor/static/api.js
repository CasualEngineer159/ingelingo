// Thin REST client, German TTS preview, and shared UI helpers for IngeLingo Content Editor.

export async function apiGet(path) {
  const res = await fetch(path, { cache: "no-store" });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

export async function apiPut(path, payload) {
  const res = await fetch(path, {
    method: "PUT",
    headers: { "Content-Type": "application/json; charset=utf-8" },
    body: JSON.stringify(payload),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

export async function apiPost(path, payload = {}) {
  const res = await fetch(path, {
    method: "POST",
    headers: { "Content-Type": "application/json; charset=utf-8" },
    body: JSON.stringify(payload),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

export function speakDe(text, rate = 1.0) {
  if (!text || !("speechSynthesis" in window)) {
    showToast("Prohlížeč nepodporuje Web Speech TTS.", "warn");
    return;
  }
  window.speechSynthesis.cancel();
  const utter = new SpeechSynthesisUtterance(text);
  utter.lang = "de-DE";
  utter.rate = rate;
  const voices = window.speechSynthesis.getVoices();
  const deVoice = voices.find((v) => v.lang && v.lang.toLowerCase().startsWith("de"));
  if (deVoice) utter.voice = deVoice;
  window.speechSynthesis.speak(utter);
}

export function showToast(message, kind = "info") {
  const host = document.getElementById("toast-host");
  if (!host) return;
  const el = document.createElement("div");
  el.className = `toast toast-${kind}`;
  el.textContent = message;
  host.appendChild(el);
  setTimeout(() => {
    el.classList.add("toast-hide");
    setTimeout(() => el.remove(), 250);
  }, 3200);
}

export function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === undefined || v === null) continue;
    if (k === "className") {
      node.className = v;
    } else if (k === "dataset") {
      for (const [dk, dv] of Object.entries(v)) node.dataset[dk] = dv;
    } else if (k.startsWith("on") && typeof v === "function") {
      node.addEventListener(k.slice(2).toLowerCase(), v);
    } else if (k === "checked" || k === "disabled" || k === "selected") {
      node[k] = Boolean(v);
    } else if (k === "value") {
      node.value = v;
    } else {
      node.setAttribute(k, String(v));
    }
  }
  for (const ch of children.flat()) {
    if (ch === null || ch === undefined || ch === false) continue;
    node.appendChild(typeof ch === "string" ? document.createTextNode(ch) : ch);
  }
  return node;
}

export function cloneJson(obj) {
  return JSON.parse(JSON.stringify(obj));
}

export function createStarterStep(type, stepId, grammarRefId = "") {
  const base = {
    id: stepId,
    type,
    promptCs: "",
    explanationCs: "",
    grammarRefId: grammarRefId || undefined,
  };
  const clean = (obj) => {
    if (!obj.grammarRefId) delete obj.grammarRefId;
    return obj;
  };
  switch (type) {
    case "VOCAB_INTRO":
      return clean({
        id: stepId,
        type,
        titleCs: "Nová slovíčka",
        introNoteCs: "Prohlédni si nová slovíčka a poslechni si výslovnost.",
        vocabCards: [
          {
            lexiconId: "lex_guten_tag",
            germanDisplay: "Guten Tag!",
            czechDisplay: "Dobrý den!",
            exampleDe: "Guten Tag!",
            exampleCs: "Dobrý den!",
          },
        ],
      });
    case "GRAMMAR_INTRO":
      return clean({
        id: stepId,
        type,
        titleCs: "Gramatické pravidlo",
        grammarRefId: grammarRefId || "l01_g_sentences",
        patternExamples: [{ de: "Ich komme aus Prag.", highlight: "komme", cs: "Pocházím z Prahy." }],
        ruleSummaryCs: "Stručné české vysvětlení vzorce.",
        table: { headers: ["Osoba", "Tvar"], rows: [["ich", "komme"]] },
      });
    case "MULTIPLE_CHOICE":
      return clean({
        ...base,
        promptCs: "Vyber správnou možnost:",
        promptDe: "",
        options: ["Možnost 1", "Možnost 2", "Možnost 3", "Možnost 4"],
        correctOptionIndex: 0,
      });
    case "FILL_IN_BLANK":
      return clean({
        ...base,
        promptCs: "Doplň chybějící tvar:",
        sentenceBeforeBlank: "Ich ",
        sentenceAfterBlank: " aus Prag.",
        blankHintCs: "1. osoba od kommen",
        acceptableAnswers: ["komme"],
      });
    case "TILE_BUILDER":
      return clean({
        ...base,
        promptCs: "Sestav větu ze slovních dlaždic:",
        tiles: ["Ich", "komme", "aus", "Prag.", "du"],
        acceptableAnswers: ["Ich komme aus Prag."],
      });
    case "TRANSLATION":
      return clean({
        ...base,
        direction: "CS_TO_DE",
        promptCs: "Přelož do němčiny: „Pocházím z Prahy.“",
        acceptableAnswers: ["Ich komme aus Prag"],
      });
    case "MATCHING_PAIRS":
      return clean({
        ...base,
        promptCs: "Spoj německé výrazy s českým překladem:",
        pairs: [
          { id: "p1", left: "Guten Tag!", right: "Dobrý den!" },
          { id: "p2", left: "Hallo!", right: "Ahoj!" },
        ],
      });
    case "LISTENING":
      return clean({
        ...base,
        listeningMode: "DICTATION",
        promptCs: "Poslechni si větu a přesně ji napiš:",
        audioTextDe: "Guten Tag!",
        hintPromptCs: "Napiš přesně, co jsi slyšel(a)",
        acceptableAnswers: ["Guten Tag"],
      });
    case "READING_COMPREHENSION":
      return clean({
        ...base,
        subMode: "QUESTIONS",
        promptCs: "Přečti si text a odpověz na otázky:",
        readingTitleDe: "Kurzprofil",
        readingTextDe: "Guten Tag! Ich heiße Tomáš und komme aus Prag.",
        questions: [
          {
            id: `${stepId}_q1`,
            questionCs: "Odkud pochází Tomáš?",
            options: ["Z Prahy", "Z Vídně", "Z Berlína"],
            correctOptionIndex: 0,
          },
        ],
      });
    case "SENTENCE_ORDER":
      return clean({
        ...base,
        promptCs: "Seřaď věty do logického pořadí:",
        contextCs: "Od pozdravu po rozloučení:",
        scrambledSentences: ["Auf Wiedersehen!", "Guten Tag!", "Ich heiße Tomáš."],
        correctOrderIndices: [1, 2, 0],
      });
    case "TENSE_TRANSFORM":
      return clean({
        ...base,
        promptCs: "Převeď větu podle zadání:",
        sourceDe: "Sie kommen aus Prag.",
        targetInstructionCs: "Přesuň sloveso na 1. místo (zjišťovací otázka).",
        acceptableAnswers: ["Kommen Sie aus Prag"],
      });
    case "SPEAKING":
      return clean({
        ...base,
        promptCs: "Vyslov větu německy nahlas:",
        targetSentenceDe: "Guten Tag!",
        acceptableVariants: ["Guten Tag"],
        speakingFallback: {
          id: `${stepId}_fb`,
          type: "LISTENING",
          listeningMode: "DICTATION",
          promptCs: "Náhradní poslech: Napiš slyšenou větu:",
          audioTextDe: "Guten Tag!",
          acceptableAnswers: ["Guten Tag"],
          explanationCs: base.explanationCs,
          grammarRefId: grammarRefId || "l01_g_basics",
        },
      });
    default:
      return clean(base);
  }
}
