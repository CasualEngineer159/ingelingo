// Structured editor for all 12 ExerciseType variants + inline template tester + raw JSON fallback.

import { apiPost, cloneJson, el, showToast, speakDe } from "./api.js";

export const EXERCISE_TYPES = [
  "VOCAB_INTRO",
  "GRAMMAR_INTRO",
  "MULTIPLE_CHOICE",
  "FILL_IN_BLANK",
  "TILE_BUILDER",
  "TRANSLATION",
  "MATCHING_PAIRS",
  "LISTENING",
  "READING_COMPREHENSION",
  "SENTENCE_ORDER",
  "TENSE_TRANSFORM",
  "SPEAKING",
];

function linesToArray(text) {
  return text
    .split(/\r?\n/)
    .map((s) => s.trim())
    .filter(Boolean);
}

function makeField(label, inputEl, hint = "") {
  return el(
    "div",
    { className: "field" },
    el("label", { className: "field-label" }, label),
    inputEl,
    hint ? el("div", { className: "field-hint" }, hint) : null
  );
}

function renderGermanBar(targetInput) {
  const chars = ["ä", "ö", "ü", "ß", "Ä", "Ö", "Ü"];
  return el(
    "div",
    { className: "char-bar" },
    el("span", { className: "char-bar-label" }, "Německé znaky:"),
    chars.map((ch) =>
      el(
        "button",
        {
          type: "button",
          className: "btn btn-xs btn-outline",
          onClick: () => {
            const start = targetInput.selectionStart ?? targetInput.value.length;
            const end = targetInput.selectionEnd ?? start;
            const v = targetInput.value;
            targetInput.value = v.slice(0, start) + ch + v.slice(end);
            targetInput.focus();
            targetInput.setSelectionRange(start + ch.length, start + ch.length);
            targetInput.dispatchEvent(new Event("input", { bubbles: true }));
          },
        },
        ch
      )
    )
  );
}

function renderTemplateTester(getPatterns, stepId, overridesMap) {
  const input = el("input", {
    type: "text",
    className: "input",
    placeholder: "Zadej testovací odpověď uživatele…",
  });
  const strictCheck = el("input", { type: "checkbox" });
  const resultBox = el("div", { className: "tester-result muted" }, "Zadej testovací text a klikni na Otestovat.");

  const runTest = async () => {
    try {
      const patterns = getPatterns();
      const extras = stepId && overridesMap ? overridesMap[stepId] || [] : [];
      const res = await apiPost("/api/evaluate-template", {
        patterns,
        extraOverrides: extras,
        userInput: input.value,
        strictUmlauts: strictCheck.checked,
      });
      resultBox.className = `tester-result status-${res.status}`;
      const badge =
        res.status === "correct"
          ? "✓ UZNÁNO"
          : res.status === "almost"
          ? "~ SKORO SPRÁVNĚ (žluté varování)"
          : "✕ NEUZNÁNO";
      resultBox.innerHTML = "";
      resultBox.append(
        el("strong", {}, badge),
        el("span", {}, ` · Vygenerováno ${res.expandedCount} variant`),
        res.hintCs ? el("div", {}, res.hintCs) : null,
        el("div", { className: "muted" }, `Očekáváno / shoda: ${res.matchedOrExpected || "—"}`),
        res.sampleCandidates?.length
          ? el(
              "details",
              {},
              el("summary", {}, `Ukázka rozbalených variant (${res.sampleCandidates.length})`),
              el("div", { className: "cand-list" }, res.sampleCandidates.join(" · "))
            )
          : null
      );
    } catch (err) {
      showToast(err.message, "error");
    }
  };

  return el(
    "div",
    { className: "subcard" },
    el("div", { className: "subcard-title" }, "Živý tester šablon (a|b) a [volitelné]"),
    el(
      "div",
      { className: "row-gap" },
      input,
      el("label", { className: "check-inline" }, strictCheck, "Přísné přehlásky (Zlato/Stan)"),
      el("button", { type: "button", className: "btn btn-sm btn-secondary", onClick: runTest }, "Otestovat")
    ),
    renderGermanBar(input),
    resultBox
  );
}

function renderAcceptableAnswersSection(step, notifyChange, overridesMap, label = "Přijatelné odpovědi (1 šablona na řádek)") {
  const ta = el("textarea", {
    className: "textarea mono",
    rows: 4,
    value: (step.acceptableAnswers || []).join("\n"),
    onInput: () => {
      step.acceptableAnswers = linesToArray(ta.value);
      notifyChange();
    },
  });
  return el(
    "div",
    { className: "stack-sm" },
    makeField(label, ta, "Podporuje (varianta1|varianta2) a [volitelné]. Nepiš náhrady ae/oe/ue/ss."),
    renderGermanBar(ta),
    renderTemplateTester(() => step.acceptableAnswers || [], step.id, overridesMap)
  );
}

function renderMcInlineEditor(mcObj, notifyChange, heading = "Zahřívací ověření (MULTIPLE_CHOICE)") {
  if (!mcObj) return null;
  if (!Array.isArray(mcObj.options)) mcObj.options = ["", "", "", ""];

  const promptIn = el("input", {
    type: "text",
    className: "input",
    value: mcObj.promptCs || "",
    onInput: () => {
      mcObj.promptCs = promptIn.value;
      notifyChange();
    },
  });
  const explIn = el("input", {
    type: "text",
    className: "input",
    value: mcObj.explanationCs || "",
    onInput: () => {
      mcObj.explanationCs = explIn.value;
      notifyChange();
    },
  });

  const optsWrap = el("div", { className: "stack-xs" });
  const redrawOpts = () => {
    optsWrap.innerHTML = "";
    mcObj.options.forEach((opt, i) => {
      const radio = el("input", {
        type: "radio",
        name: `mc_${mcObj.id}_${Math.random()}`,
        checked: mcObj.correctOptionIndex === i,
        onChange: () => {
          mcObj.correctOptionIndex = i;
          notifyChange();
        },
      });
      const txt = el("input", {
        type: "text",
        className: "input",
        value: opt,
        onInput: () => {
          mcObj.options[i] = txt.value;
          notifyChange();
        },
      });
      const delBtn = el(
        "button",
        {
          type: "button",
          className: "btn btn-xs btn-danger-ghost",
          onClick: () => {
            if (mcObj.options.length <= 2) return;
            mcObj.options.splice(i, 1);
            if ((mcObj.correctOptionIndex || 0) >= mcObj.options.length) mcObj.correctOptionIndex = 0;
            redrawOpts();
            notifyChange();
          },
        },
        "×"
      );
      optsWrap.appendChild(el("div", { className: "row-gap" }, radio, txt, delBtn));
    });
  };
  redrawOpts();

  const extraDistIn = el("textarea", {
    className: "textarea",
    rows: 2,
    placeholder: "Volitelné další nesprávné možnosti pro losování (1 na řádek)…",
    value: (mcObj.extraDistractors || []).join("\n"),
    onInput: () => {
      const list = linesToArray(extraDistIn.value);
      if (list.length) mcObj.extraDistractors = list;
      else delete mcObj.extraDistractors;
      notifyChange();
    },
  });

  return el(
    "div",
    { className: "subcard" },
    el("div", { className: "subcard-title" }, heading),
    makeField("Zadání (promptCs)", promptIn),
    el("div", { className: "field-label" }, "Možnosti (vyber správnou):"),
    optsWrap,
    el(
      "button",
      {
        type: "button",
        className: "btn btn-xs btn-outline",
        onClick: () => {
          mcObj.options.push("");
          redrawOpts();
          notifyChange();
        },
      },
      "+ Přidat možnost"
    ),
    makeField("Pool dalších distraktorů (extraDistractors, 1 na řádek)", extraDistIn),
    makeField("Vysvětlení (explanationCs)", explIn)
  );
}

/**
 * Renders the full structured editor for [step] into [container].
 * Calls [onMutate] when step fields change, and [onReplaceStep(newObj)] when type/raw JSON replaces it.
 */
export function renderStepEditor(container, step, context, callbacks) {
  const { grammarSections = [], lexiconEntries = [], overridesMap = {} } = context;
  const { onMutate, onReplaceStep } = callbacks;
  container.innerHTML = "";

  const notifyChange = () => onMutate(step);

  // Common metadata card
  const idInput = el("input", {
    type: "text",
    className: "input mono",
    value: step.id || "",
    onInput: () => {
      step.id = idInput.value.trim();
      notifyChange();
    },
  });

  const typeSelect = el(
    "select",
    {
      className: "select",
      onChange: () => {
        if (typeSelect.value !== step.type) {
          step.type = typeSelect.value;
          notifyChange();
          onReplaceStep(step);
        }
      },
    },
    EXERCISE_TYPES.map((t) => el("option", { value: t, selected: t === step.type }, t))
  );

  const grammarSelect = el(
    "select",
    {
      className: "select",
      onChange: () => {
        if (grammarSelect.value) step.grammarRefId = grammarSelect.value;
        else delete step.grammarRefId;
        notifyChange();
      },
    },
    el("option", { value: "", selected: !step.grammarRefId }, "— bez odkazu na gramatiku —"),
    grammarSections.map((g) =>
      el("option", { value: g.id, selected: g.id === step.grammarRefId }, `${g.id} · ${g.titleCs}`)
    )
  );

  const reviewInput = el("input", {
    type: "number",
    className: "input",
    min: "1",
    max: "16",
    placeholder: "např. 1",
    value: step.reviewFromLesson ?? "",
    onInput: () => {
      const n = parseInt(reviewInput.value, 10);
      if (Number.isFinite(n) && n > 0) step.reviewFromLesson = n;
      else delete step.reviewFromLesson;
      notifyChange();
    },
  });

  const promptCsIn = el("textarea", {
    className: "textarea",
    rows: 2,
    value: step.promptCs || "",
    onInput: () => {
      step.promptCs = promptCsIn.value;
      notifyChange();
    },
  });

  const promptDeIn = el("input", {
    type: "text",
    className: "input",
    value: step.promptDe || "",
    placeholder: "Volitelný klikatelný německý text nad možnostmi…",
    onInput: () => {
      if (promptDeIn.value) step.promptDe = promptDeIn.value;
      else delete step.promptDe;
      notifyChange();
    },
  });

  const explIn = el("textarea", {
    className: "textarea",
    rows: 2,
    value: step.explanationCs || "",
    onInput: () => {
      step.explanationCs = explIn.value;
      notifyChange();
    },
  });

  const conceptTagIn = el("input", {
    type: "text",
    className: "input",
    placeholder: "např. verb_sein, w_woher, country_article",
    value: step.conceptTag || "",
    onInput: () => {
      const v = conceptTagIn.value.trim();
      if (v) step.conceptTag = v;
      else delete step.conceptTag;
      notifyChange();
    },
  });

  // newWordIds chip picker
  const nwChips = el("div", { className: "chips-wrap" });
  const nwListId = "lexicon-id-datalist";
  const nwInput = el("input", {
    type: "text",
    className: "input mono",
    list: nwListId,
    placeholder: "Přidat lex_... (ZPD fialové zvýraznění)",
  });
  const redrawNewWords = () => {
    nwChips.innerHTML = "";
    (step.newWordIds || []).forEach((nw, idx) => {
      const entry = lexiconEntries.find((e) => e.id === nw);
      nwChips.appendChild(
        el(
          "span",
          { className: "chip chip-purple" },
          entry ? `${nw} (${entry.lemma})` : nw,
          el(
            "button",
            {
              type: "button",
              className: "chip-x",
              onClick: () => {
                step.newWordIds.splice(idx, 1);
                if (step.newWordIds.length === 0) delete step.newWordIds;
                redrawNewWords();
                notifyChange();
              },
            },
            "×"
          )
        )
      );
    });
  };
  redrawNewWords();

  const commonCard = el(
    "div",
    { className: "card" },
    el("div", { className: "card-title" }, "Společné parametry kroku"),
    el("div", { className: "grid-2" }, makeField("ID kroku", idInput), makeField("Typ kroku", typeSelect)),
    el("div", { className: "grid-2" }, makeField("Odkaz na gramatiku (grammarRefId)", grammarSelect), makeField("Opakování ze starší lekce (reviewFromLesson)", reviewInput)),
    makeField("Konceptuální štítek pro anti-streak (conceptTag, volitelné)", conceptTagIn),
    makeField("Zadání česky (promptCs)", promptCsIn),
    step.type !== "VOCAB_INTRO" && step.type !== "GRAMMAR_INTRO"
      ? makeField(
          "Německý kontext zadání (promptDe, volitelné)",
          el(
            "div",
            { className: "row-gap" },
            promptDeIn,
            el("button", { type: "button", className: "btn btn-xs btn-outline", onClick: () => speakDe(promptDeIn.value) }, "🔊")
          )
        )
      : null,
    step.type !== "VOCAB_INTRO" && step.type !== "GRAMMAR_INTRO"
      ? makeField("Vysvětlení po odpovědi (explanationCs)", explIn)
      : null,
    el(
      "div",
      { className: "field" },
      el("label", { className: "field-label" }, "Nová slova ve větě (newWordIds – fialové zvýraznění)"),
      nwChips,
      el(
        "div",
        { className: "row-gap" },
        nwInput,
        el(
          "button",
          {
            type: "button",
            className: "btn btn-sm btn-outline",
            onClick: () => {
              const val = nwInput.value.trim();
              if (!val) return;
              if (!Array.isArray(step.newWordIds)) step.newWordIds = [];
              if (!step.newWordIds.includes(val)) step.newWordIds.push(val);
              nwInput.value = "";
              redrawNewWords();
              notifyChange();
            },
          },
          "+ Přidat"
        )
      )
    )
  );

  // Type-specific body card
  const bodyCard = el("div", { className: "card stack-md" }, el("div", { className: "card-title" }, `Parametry typu ${step.type}`));

  if (step.type === "VOCAB_INTRO") {
    const titleIn = el("input", {
      type: "text",
      className: "input",
      value: step.titleCs || "",
      onInput: () => {
        step.titleCs = titleIn.value;
        notifyChange();
      },
    });
    const noteIn = el("textarea", {
      className: "textarea",
      rows: 2,
      value: step.introNoteCs || "",
      onInput: () => {
        step.introNoteCs = noteIn.value;
        notifyChange();
      },
    });
    if (!Array.isArray(step.vocabCards)) step.vocabCards = [];
    const cardsHost = el("div", { className: "stack-sm" });
    const redrawCards = () => {
      cardsHost.innerHTML = "";
      step.vocabCards.forEach((vc, idx) => {
        const lexIn = el("input", {
          type: "text",
          className: "input mono",
          list: nwListId,
          value: vc.lexiconId || "",
          onInput: () => {
            vc.lexiconId = lexIn.value.trim();
            notifyChange();
          },
        });
        const deIn = el("input", {
          type: "text",
          className: "input",
          value: vc.germanDisplay || "",
          onInput: () => {
            vc.germanDisplay = deIn.value;
            notifyChange();
          },
        });
        const csIn = el("input", {
          type: "text",
          className: "input",
          value: vc.czechDisplay || "",
          onInput: () => {
            vc.czechDisplay = csIn.value;
            notifyChange();
          },
        });
        const exDeIn = el("input", {
          type: "text",
          className: "input",
          value: vc.exampleDe || "",
          onInput: () => {
            vc.exampleDe = exDeIn.value;
            notifyChange();
          },
        });
        const exCsIn = el("input", {
          type: "text",
          className: "input",
          value: vc.exampleCs || "",
          onInput: () => {
            vc.exampleCs = exCsIn.value;
            notifyChange();
          },
        });
        cardsHost.appendChild(
          el(
            "div",
            { className: "subcard" },
            el(
              "div",
              { className: "row-between" },
              el("strong", {}, `Karta #${idx + 1}`),
              el(
                "div",
                { className: "row-gap" },
                el("button", { type: "button", className: "btn btn-xs btn-outline", onClick: () => speakDe(deIn.value) }, "🔊 Slovo"),
                el(
                  "button",
                  {
                    type: "button",
                    className: "btn btn-xs btn-danger-ghost",
                    onClick: () => {
                      step.vocabCards.splice(idx, 1);
                      redrawCards();
                      notifyChange();
                    },
                  },
                  "Smazat kartu"
                )
              )
            ),
            el("div", { className: "grid-3" }, makeField("lexiconId", lexIn), makeField("Německy (display)", deIn), makeField("Česky", csIn)),
            el("div", { className: "grid-2" }, makeField("Příkladová věta DE", exDeIn), makeField("Překlad příkladu CS", exCsIn))
          )
        );
      });
    };
    redrawCards();

    const warmupHost = el("div", { className: "stack-sm" });
    const redrawWarmup = () => {
      warmupHost.innerHTML = "";
      if (step.warmupExercise) {
        warmupHost.appendChild(renderMcInlineEditor(step.warmupExercise, notifyChange));
        warmupHost.appendChild(
          el(
            "button",
            {
              type: "button",
              className: "btn btn-xs btn-danger-ghost",
              onClick: () => {
                delete step.warmupExercise;
                redrawWarmup();
                notifyChange();
              },
            },
            "Odebrat zahřívací otázku"
          )
        );
      } else {
        warmupHost.appendChild(
          el(
            "button",
            {
              type: "button",
              className: "btn btn-sm btn-outline",
              onClick: () => {
                step.warmupExercise = {
                  id: `${step.id}_w1`,
                  type: "MULTIPLE_CHOICE",
                  promptCs: "Rychlé zahřátí (bez ztráty karabinky):",
                  options: ["", "", "", ""],
                  correctOptionIndex: 0,
                  explanationCs: "",
                  grammarRefId: step.grammarRefId || undefined,
                };
                redrawWarmup();
                notifyChange();
              },
            },
            "+ Přidat zahřívací MC otázku"
          )
        );
      }
    };
    redrawWarmup();

    bodyCard.append(
      makeField("Nadpis karty (titleCs)", titleIn),
      makeField("Úvodní poznámka (introNoteCs)", noteIn),
      cardsHost,
      el(
        "button",
        {
          type: "button",
          className: "btn btn-sm btn-secondary",
          onClick: () => {
            step.vocabCards.push({ lexiconId: "", germanDisplay: "", czechDisplay: "", exampleDe: "", exampleCs: "" });
            redrawCards();
            notifyChange();
          },
        },
        "+ Přidat slovíčkovou kartu"
      ),
      warmupHost
    );
  } else if (step.type === "GRAMMAR_INTRO") {
    const titleIn = el("input", {
      type: "text",
      className: "input",
      value: step.titleCs || "",
      onInput: () => {
        step.titleCs = titleIn.value;
        notifyChange();
      },
    });
    const sumIn = el("textarea", {
      className: "textarea",
      rows: 3,
      value: step.ruleSummaryCs || "",
      onInput: () => {
        step.ruleSummaryCs = sumIn.value;
        notifyChange();
      },
    });
    if (!Array.isArray(step.patternExamples)) step.patternExamples = [];
    const exHost = el("div", { className: "stack-xs" });
    const redrawExamples = () => {
      exHost.innerHTML = "";
      step.patternExamples.forEach((pe, idx) => {
        const d = el("input", { type: "text", className: "input", placeholder: "Věta DE", value: pe.de || "", onInput: () => { pe.de = d.value; notifyChange(); } });
        const h = el("input", { type: "text", className: "input", placeholder: "Zvýraznění", value: pe.highlight || "", onInput: () => { pe.highlight = h.value; notifyChange(); } });
        const c = el("input", { type: "text", className: "input", placeholder: "Překlad CS", value: pe.cs || "", onInput: () => { pe.cs = c.value; notifyChange(); } });
        const del = el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { step.patternExamples.splice(idx, 1); redrawExamples(); notifyChange(); } }, "×");
        exHost.appendChild(el("div", { className: "row-gap" }, d, h, c, del));
      });
    };
    redrawExamples();

    const tableHost = el("div", { className: "subcard" });
    const redrawTable = () => {
      tableHost.innerHTML = "";
      tableHost.appendChild(el("div", { className: "subcard-title" }, "Gramatická tabulka (volitelná)"));
      if (!step.table) {
        tableHost.appendChild(
          el("button", { type: "button", className: "btn btn-sm btn-outline", onClick: () => { step.table = { headers: ["Sloupec 1", "Sloupec 2"], rows: [["", ""]] }; redrawTable(); notifyChange(); } }, "+ Přidat tabulku")
        );
        return;
      }
      const hdrIn = el("input", {
        type: "text",
        className: "input",
        value: (step.table.headers || []).join(" | "),
        onInput: () => {
          step.table.headers = hdrIn.value.split("|").map((s) => s.trim());
          notifyChange();
        },
      });
      const rowsIn = el("textarea", {
        className: "textarea mono",
        rows: 4,
        value: (step.table.rows || []).map((r) => r.join(" | ")).join("\n"),
        onInput: () => {
          step.table.rows = linesToArray(rowsIn.value).map((line) => line.split("|").map((s) => s.trim()));
          notifyChange();
        },
      });
      tableHost.append(
        makeField("Hlavičky sloupců (oddělené |)", hdrIn),
        makeField("Řádky (1 řádek = 1 záznam, buňky oddělené |)", rowsIn),
        el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { delete step.table; redrawTable(); notifyChange(); } }, "Odstranit tabulku")
      );
    };
    redrawTable();

    const warmHost = el("div", { className: "stack-sm" });
    const redrawWarm = () => {
      warmHost.innerHTML = "";
      const first = (step.warmupSteps || [])[0];
      if (first) {
        warmHost.appendChild(renderMcInlineEditor(first, notifyChange));
        warmHost.appendChild(
          el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { delete step.warmupSteps; redrawWarm(); notifyChange(); } }, "Odebrat zahřívací krok")
        );
      } else {
        warmHost.appendChild(
          el("button", {
            type: "button",
            className: "btn btn-sm btn-outline",
            onClick: () => {
              step.warmupSteps = [{
                id: `${step.id}_w1`,
                type: "MULTIPLE_CHOICE",
                promptCs: "Zahřívací ověření (bez ztráty karabinky):",
                options: ["", "", "", ""],
                correctOptionIndex: 0,
                explanationCs: "",
                grammarRefId: step.grammarRefId || undefined,
              }];
              redrawWarm();
              notifyChange();
            },
          }, "+ Přidat zahřívací krok")
        );
      }
    };
    redrawWarm();

    bodyCard.append(
      makeField("Nadpis výkladu (titleCs)", titleIn),
      makeField("České shrnutí pravidla (ruleSummaryCs)", sumIn),
      el("div", { className: "field-label" }, "Kontrastní příklady (patternExamples)"),
      exHost,
      el("button", { type: "button", className: "btn btn-xs btn-outline", onClick: () => { step.patternExamples.push({ de: "", highlight: "", cs: "" }); redrawExamples(); notifyChange(); } }, "+ Přidat příklad"),
      tableHost,
      warmHost
    );
  } else if (step.type === "MULTIPLE_CHOICE") {
    bodyCard.appendChild(renderMcInlineEditor(step, notifyChange, "Možnosti výběru"));
  } else if (step.type === "FILL_IN_BLANK") {
    const beforeIn = el("input", { type: "text", className: "input", value: step.sentenceBeforeBlank || "", onInput: () => { step.sentenceBeforeBlank = beforeIn.value; updatePrev(); notifyChange(); } });
    const afterIn = el("input", { type: "text", className: "input", value: step.sentenceAfterBlank || "", onInput: () => { step.sentenceAfterBlank = afterIn.value; updatePrev(); notifyChange(); } });
    const hintIn = el("input", { type: "text", className: "input", value: step.blankHintCs || "", onInput: () => { step.blankHintCs = hintIn.value; notifyChange(); } });
    const prev = el("div", { className: "preview-box" });
    const updatePrev = () => {
      prev.textContent = `${beforeIn.value}[_____]${afterIn.value}`;
    };
    updatePrev();
    bodyCard.append(
      prev,
      el("div", { className: "grid-2" }, makeField("Text před mezerou (vč. koncové mezery)", beforeIn), makeField("Text za mezerou (vč. úvodní mezery)", afterIn)),
      makeField("Nápověda v poli (blankHintCs)", hintIn),
      renderAcceptableAnswersSection(step, notifyChange, overridesMap)
    );
  } else if (step.type === "TILE_BUILDER") {
    const tilesIn = el("textarea", {
      className: "textarea mono",
      rows: 2,
      value: (step.tiles || []).join(" | "),
      onInput: () => {
        step.tiles = tilesIn.value.split("|").map((s) => s.trim()).filter(Boolean);
        warnEl.style.display = (step.tiles.includes(",") || (step.extraDistractorTiles || []).includes(",")) ? "block" : "none";
        notifyChange();
      },
    });
    const extraTilesIn = el("textarea", {
      className: "textarea mono",
      rows: 2,
      placeholder: "např. bist | sind | aus",
      value: (step.extraDistractorTiles || []).join(" | "),
      onInput: () => {
        const list = extraTilesIn.value.split("|").map((s) => s.trim()).filter(Boolean);
        if (list.length) step.extraDistractorTiles = list;
        else delete step.extraDistractorTiles;
        warnEl.style.display = (step.tiles.includes(",") || list.includes(",")) ? "block" : "none";
        notifyChange();
      },
    });
    const warnEl = el("div", { className: "inline-warn", style: (step.tiles?.includes(",") || step.extraDistractorTiles?.includes(",")) ? "" : "display:none" }, "Pozor: Samostatná dlaždice ',' rozbije spojování vět! Čárku přilep ke slovu (např. 'Hallo,').");
    bodyCard.append(
      makeField("Dlaždice oddělené svislítkem | (základní sada)", tilesIn),
      makeField("Pool extra distraktorů oddělených | (extraDistractorTiles)", extraTilesIn),
      warnEl,
      renderAcceptableAnswersSection(step, notifyChange, overridesMap)
    );
  } else if (step.type === "TRANSLATION") {
    const dirSel = el(
      "select",
      {
        className: "select",
        onChange: () => {
          step.direction = dirSel.value;
          notifyChange();
        },
      },
      el("option", { value: "CS_TO_DE", selected: step.direction !== "DE_TO_CS" }, "CS_TO_DE (Z češtiny do němčiny – zadání je v promptCs)"),
      el("option", { value: "DE_TO_CS", selected: step.direction === "DE_TO_CS" }, "DE_TO_CS (Z němčiny do češtiny – zobrazí sourceText)")
    );
    const srcIn = el("input", {
      type: "text",
      className: "input",
      value: step.sourceText || "",
      placeholder: "Pouze pro DE_TO_CS (klikatelná německá věta)…",
      onInput: () => {
        if (srcIn.value) step.sourceText = srcIn.value;
        else delete step.sourceText;
        notifyChange();
      },
    });
    bodyCard.append(
      makeField("Směr překladu (direction)", dirSel),
      makeField("Zdrojová věta DE (sourceText – jen pro DE_TO_CS)", srcIn),
      renderAcceptableAnswersSection(step, notifyChange, overridesMap)
    );
  } else if (step.type === "MATCHING_PAIRS") {
    if (!Array.isArray(step.pairs)) step.pairs = [];
    const pairsHost = el("div", { className: "stack-xs" });
    const redrawPairs = () => {
      pairsHost.innerHTML = "";
      step.pairs.forEach((p, idx) => {
        const l = el("input", { type: "text", className: "input", value: p.left || "", onInput: () => { p.left = l.value; notifyChange(); } });
        const r = el("input", { type: "text", className: "input", value: p.right || "", onInput: () => { p.right = r.value; notifyChange(); } });
        const del = el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { step.pairs.splice(idx, 1); redrawPairs(); notifyChange(); } }, "×");
        pairsHost.appendChild(el("div", { className: "row-gap" }, el("span", { className: "mono muted" }, p.id || `p${idx + 1}`), l, r, del));
      });
    };
    redrawPairs();
    const displayCountIn = el("input", {
      type: "number",
      className: "input",
      min: "2",
      placeholder: "všechny dvojice",
      value: step.displayPairCount ?? "",
      onInput: () => {
        const n = parseInt(displayCountIn.value, 10);
        if (Number.isFinite(n) && n >= 2) step.displayPairCount = n;
        else delete step.displayPairCount;
        notifyChange();
      },
    });
    bodyCard.append(
      makeField("Počet zobrazených dvojic v jedné relaci (displayPairCount, volitelné)", displayCountIn),
      pairsHost,
      el("button", {
        type: "button",
        className: "btn btn-sm btn-outline",
        onClick: () => {
          step.pairs.push({ id: `p${step.pairs.length + 1}`, left: "", right: "" });
          redrawPairs();
          notifyChange();
        },
      }, "+ Přidat dvojici")
    );
  } else if (step.type === "LISTENING") {
    const modeSel = el(
      "select",
      {
        className: "select",
        onChange: () => {
          step.listeningMode = modeSel.value;
          redrawMode();
          notifyChange();
        },
      },
      el("option", { value: "DICTATION", selected: step.listeningMode !== "CHOICE" }, "DICTATION (Uživatel píše, co slyšel)"),
      el("option", { value: "CHOICE", selected: step.listeningMode === "CHOICE" }, "CHOICE (Výběr ze 4 možností)")
    );
    const audioIn = el("input", {
      type: "text",
      className: "input",
      value: step.audioTextDe || "",
      onInput: () => {
        step.audioTextDe = audioIn.value;
        notifyChange();
      },
    });
    const modeBody = el("div", { className: "stack-sm" });
    const redrawMode = () => {
      modeBody.innerHTML = "";
      if (step.listeningMode === "CHOICE") {
        modeBody.appendChild(renderMcInlineEditor(step, notifyChange, "Možnosti poslechu"));
      } else {
        const hintIn = el("input", {
          type: "text",
          className: "input",
          value: step.hintPromptCs || "",
          onInput: () => {
            step.hintPromptCs = hintIn.value;
            notifyChange();
          },
        });
        modeBody.append(
          makeField("Popisek pole (hintPromptCs)", hintIn),
          renderAcceptableAnswersSection(step, notifyChange, overridesMap)
        );
      }
    };
    redrawMode();
    bodyCard.append(
      makeField("Režim poslechu (listeningMode)", modeSel),
      makeField(
        "Německý text pro TTS (audioTextDe)",
        el(
          "div",
          { className: "row-gap" },
          audioIn,
          el("button", { type: "button", className: "btn btn-sm btn-secondary", onClick: () => speakDe(audioIn.value, 1.0) }, "🔊 1.0×"),
          el("button", { type: "button", className: "btn btn-sm btn-outline", onClick: () => speakDe(audioIn.value, 0.7) }, "🐢 0.7×")
        )
      ),
      modeBody
    );
  } else if (step.type === "READING_COMPREHENSION") {
    const subSel = el(
      "select",
      {
        className: "select",
        onChange: () => {
          step.subMode = subSel.value;
          redrawSubMode();
          notifyChange();
        },
      },
      el("option", { value: "QUESTIONS", selected: step.subMode !== "CLOZE_BANK" }, "QUESTIONS (Otázky s porozuměním)"),
      el("option", { value: "CLOZE_BANK", selected: step.subMode === "CLOZE_BANK" }, "CLOZE_BANK (Doplňování slov do {{1}}, {{2}}…)")
    );
    const titleIn = el("input", { type: "text", className: "input", value: step.readingTitleDe || "", onInput: () => { step.readingTitleDe = titleIn.value; notifyChange(); } });
    const textIn = el("textarea", {
      className: "textarea",
      rows: 5,
      value: step.readingTextDe || "",
      onInput: () => {
        step.readingTextDe = textIn.value;
        if (step.subMode === "CLOZE_BANK") redrawSubMode();
        notifyChange();
      },
    });
    const subBody = el("div", { className: "stack-sm" });
    const redrawSubMode = () => {
      subBody.innerHTML = "";
      if (step.subMode === "CLOZE_BANK") {
        if (!Array.isArray(step.wordBank)) step.wordBank = [];
        if (!step.correctAnswersBySlot) step.correctAnswersBySlot = {};
        const wbIn = el("input", {
          type: "text",
          className: "input",
          value: step.wordBank.join(" | "),
          onInput: () => {
            step.wordBank = wbIn.value.split("|").map((s) => s.trim()).filter(Boolean);
            redrawSlots();
            notifyChange();
          },
        });
        const slotsHost = el("div", { className: "stack-xs" });
        const redrawSlots = () => {
          slotsHost.innerHTML = "";
          const slots = [...new Set([...(step.readingTextDe || "").matchAll(/\{\{(\d+)\}\}/g)].map((m) => m[1]))];
          if (slots.length === 0) {
            slotsHost.appendChild(el("div", { className: "muted" }, "V textu zatím nejsou žádné mezery {{1}}, {{2}}…"));
            return;
          }
          slots.forEach((slot) => {
            const sel = el(
              "select",
              {
                className: "select",
                onChange: () => {
                  step.correctAnswersBySlot[slot] = sel.value;
                  notifyChange();
                },
              },
              el("option", { value: "" }, "— vyber správné slovo —"),
              step.wordBank.map((w) => el("option", { value: w, selected: step.correctAnswersBySlot[slot] === w }, w))
            );
            slotsHost.appendChild(el("div", { className: "row-gap" }, el("strong", {}, `Mezera {{${slot}}}:`), sel));
          });
        };
        const extraWbIn = el("input", {
          type: "text",
          className: "input",
          placeholder: "např. bin | kommt | in | bei",
          value: (step.extraWordBankDistractors || []).join(" | "),
          onInput: () => {
            const list = extraWbIn.value.split("|").map((s) => s.trim()).filter(Boolean);
            if (list.length) step.extraWordBankDistractors = list;
            else delete step.extraWordBankDistractors;
            notifyChange();
          },
        });
        redrawSlots();
        subBody.append(
          makeField("Nabídka slov (wordBank – oddělené |, každé unikátní!)", wbIn),
          makeField("Extra distraktory banky (extraWordBankDistractors – oddělené |)", extraWbIn),
          el("div", { className: "field-label" }, "Správná slova pro jednotlivé mezery:"),
          slotsHost
        );
      } else {
        if (!Array.isArray(step.questions)) step.questions = [];
        const qsHost = el("div", { className: "stack-sm" });
        const redrawQs = () => {
          qsHost.innerHTML = "";
          step.questions.forEach((q, idx) => {
            const qBox = renderMcInlineEditor(
              {
                id: q.id || `${step.id}_q${idx + 1}`,
                get promptCs() { return q.questionCs; },
                set promptCs(v) { q.questionCs = v; },
                get options() { return q.options; },
                set options(v) { q.options = v; },
                get correctOptionIndex() { return q.correctOptionIndex; },
                set correctOptionIndex(v) { q.correctOptionIndex = v; },
                get extraDistractors() { return q.extraDistractors || []; },
                set extraDistractors(v) {
                  if (v && v.length) q.extraDistractors = v;
                  else delete q.extraDistractors;
                },
                explanationCs: "",
              },
              notifyChange,
              `Otázka #${idx + 1} (${q.id || ""})`
            );
            qsHost.appendChild(qBox);
            qsHost.appendChild(
              el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { step.questions.splice(idx, 1); redrawQs(); notifyChange(); } }, "Smazat otázku")
            );
          });
        };
        redrawQs();
        subBody.append(
          qsHost,
          el("button", {
            type: "button",
            className: "btn btn-sm btn-outline",
            onClick: () => {
              step.questions.push({ id: `${step.id}_q${step.questions.length + 1}`, questionCs: "", options: ["", "", ""], correctOptionIndex: 0 });
              redrawQs();
              notifyChange();
            },
          }, "+ Přidat podotázku")
        );
      }
    };
    redrawSubMode();
    bodyCard.append(
      makeField("Podrežim čtení (subMode)", subSel),
      makeField("Nadpis textu (readingTitleDe)", titleIn),
      makeField("Text ke čtení (readingTextDe)", textIn),
      subBody
    );
  } else if (step.type === "SENTENCE_ORDER") {
    const ctxIn = el("input", { type: "text", className: "input", value: step.contextCs || "", onInput: () => { step.contextCs = ctxIn.value; notifyChange(); } });
    if (!Array.isArray(step.scrambledSentences)) step.scrambledSentences = [];
    if (!Array.isArray(step.correctOrderIndices)) step.correctOrderIndices = [];
    const sentsHost = el("div", { className: "stack-xs" });
    const orderIn = el("input", {
      type: "text",
      className: "input mono",
      value: step.correctOrderIndices.join(", "),
      onInput: () => {
        step.correctOrderIndices = orderIn.value
          .split(",")
          .map((s) => parseInt(s.trim(), 10))
          .filter((n) => Number.isFinite(n));
        updateOrderPrev();
        notifyChange();
      },
    });
    const orderPrev = el("div", { className: "preview-box" });
    const updateOrderPrev = () => {
      orderPrev.innerHTML = "";
      (step.correctOrderIndices || []).forEach((idx, pos) => {
        orderPrev.appendChild(el("div", {}, `${pos + 1}. [${idx}] ${step.scrambledSentences[idx] || "⚠️ neplatný index"}`));
      });
    };
    const redrawSents = () => {
      sentsHost.innerHTML = "";
      step.scrambledSentences.forEach((s, idx) => {
        const inp = el("input", { type: "text", className: "input", value: s, onInput: () => { step.scrambledSentences[idx] = inp.value; updateOrderPrev(); notifyChange(); } });
        const del = el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { step.scrambledSentences.splice(idx, 1); redrawSents(); updateOrderPrev(); notifyChange(); } }, "×");
        sentsHost.appendChild(el("div", { className: "row-gap" }, el("strong", { className: "mono" }, `[${idx}]`), inp, del));
      });
    };
    redrawSents();
    updateOrderPrev();
    bodyCard.append(
      makeField("Kontext (contextCs)", ctxIn),
      el("div", { className: "field-label" }, "Zamíchané věty (indexy 0..N-1):"),
      sentsHost,
      el("button", { type: "button", className: "btn btn-xs btn-outline", onClick: () => { step.scrambledSentences.push(""); redrawSents(); updateOrderPrev(); notifyChange(); } }, "+ Přidat větu"),
      makeField("Správné pořadí indexů (oddělené čárkou, např. 1, 3, 0, 2)", orderIn),
      el("div", { className: "field-label" }, "Náhled správně seřazeného dialogu:"),
      orderPrev
    );
  } else if (step.type === "TENSE_TRANSFORM") {
    const srcIn = el("input", { type: "text", className: "input", value: step.sourceDe || "", onInput: () => { step.sourceDe = srcIn.value; notifyChange(); } });
    const instrIn = el("input", { type: "text", className: "input", value: step.targetInstructionCs || "", onInput: () => { step.targetInstructionCs = instrIn.value; notifyChange(); } });
    bodyCard.append(
      makeField("Výchozí německá věta (sourceDe)", srcIn),
      makeField("Instrukce převodu (targetInstructionCs)", instrIn),
      renderAcceptableAnswersSection(step, notifyChange, overridesMap)
    );
  } else if (step.type === "SPEAKING") {
    const targetIn = el("input", { type: "text", className: "input", value: step.targetSentenceDe || "", onInput: () => { step.targetSentenceDe = targetIn.value; notifyChange(); } });
    const varsIn = el("textarea", {
      className: "textarea mono",
      rows: 3,
      value: (step.acceptableVariants || []).join("\n"),
      onInput: () => {
        step.acceptableVariants = linesToArray(varsIn.value);
        notifyChange();
      },
    });
    const fbDetails = el("details", { className: "subcard" }, el("summary", {}, "Záložní úloha (speakingFallback JSON / metadata)"));
    const fbTa = el("textarea", {
      className: "textarea mono",
      rows: 8,
      value: step.speakingFallback ? JSON.stringify(step.speakingFallback, null, 2) : "",
    });
    fbDetails.append(
      fbTa,
      el(
        "button",
        {
          type: "button",
          className: "btn btn-xs btn-outline",
          onClick: () => {
            try {
              step.speakingFallback = fbTa.value.trim() ? JSON.parse(fbTa.value) : undefined;
              notifyChange();
              showToast("speakingFallback aktualizován.", "ok");
            } catch (e) {
              showToast(`Neplatný JSON: ${e.message}`, "error");
            }
          },
        },
        "Použít fallback JSON"
      )
    );
    bodyCard.append(
      makeField(
        "Cílová věta pro vyslovení (targetSentenceDe)",
        el(
          "div",
          { className: "row-gap" },
          targetIn,
          el("button", { type: "button", className: "btn btn-sm btn-secondary", onClick: () => speakDe(targetIn.value) }, "🔊 Přehrát")
        )
      ),
      makeField("Přípustné STT varianty (acceptableVariants, 1 na řádek)", varsIn),
      fbDetails
    );
  }

  // Raw JSON collapsible editor
  const rawTa = el("textarea", {
    className: "textarea mono",
    rows: 14,
    value: JSON.stringify(step, null, 2),
  });
  const rawDetails = el(
    "details",
    { className: "card" },
    el("summary", { className: "card-title pointer" }, "Surový JSON kroku (obousměrná úprava)"),
    rawTa,
    el(
      "div",
      { className: "row-gap" },
      el(
        "button",
        {
          type: "button",
          className: "btn btn-sm btn-secondary",
          onClick: () => {
            try {
              const parsed = JSON.parse(rawTa.value);
              onReplaceStep(parsed);
              showToast("Krok načten ze surového JSONu.", "ok");
            } catch (e) {
              showToast(`Neplatný JSON: ${e.message}`, "error");
            }
          },
        },
        "Aplikovat JSON do formuláře"
      ),
      el(
        "button",
        {
          type: "button",
          className: "btn btn-sm btn-outline",
          onClick: () => {
            rawTa.value = JSON.stringify(step, null, 2);
          },
        },
        "Obnovit z formuláře"
      )
    )
  );

  container.append(commonCard, bodyCard, rawDetails);

  // Sync raw preview whenever form mutates
  const origOnMutate = onMutate;
  // Note: rawTa updates when clicking "Obnovit z formuláře" or automatically if closed
  container.addEventListener("input", () => {
    if (!rawDetails.open) rawTa.value = JSON.stringify(step, null, 2);
  });
  container.addEventListener("change", () => {
    if (!rawDetails.open) rawTa.value = JSON.stringify(step, null, 2);
  });
  void cloneJson;
  void origOnMutate;
}
