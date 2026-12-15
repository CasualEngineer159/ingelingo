// Main SPA controller for IngeLingo Content Editor (Katalog, Lekce, Lexikon, Odpovědi, Validace).

import { apiGet, apiPost, apiPut, cloneJson, createStarterStep, el, showToast, speakDe } from "./api.js";
import { EXERCISE_TYPES, renderStepEditor } from "./step_editor.js";

const POS_OPTIONS = [
  "podstatné jméno",
  "sloveso",
  "přídavné jméno",
  "příslovce",
  "zájmeno",
  "přivlastňovací zájmeno",
  "tázací zájmeno",
  "předložka",
  "spojka",
  "číslovka",
  "částice",
  "citoslovce",
  "fráze",
  "vlastní jméno",
];

const state = {
  tab: "catalog",
  catalog: null,
  lessonsMeta: [],
  lessonsCache: {},
  lexicon: null,
  overrides: null,
  validation: null,
  dirty: {
    catalog: false,
    lexicon: false,
    overrides: false,
    lessons: new Set(),
  },
  // UI selections
  activeLessonId: "lesson_01",
  lessonSubTab: "steps", // steps | vocab | grammar
  activeContainer: "A", // A, B, C, D, E, maintenancePool, testOutExercises
  activePassNum: 1,
  activeStepIndex: 0,
  stepSearch: "",
  stepTypeFilter: "",
  activeVocabIndex: 0,
  vocabSearch: "",
  activeGrammarIndex: 0,
  lexSearch: "",
  lexLessonFilter: "",
  lexPosFilter: "",
  activeLexIndex: 0,
  activeOverrideId: "",
  overrideSearch: "",
  valSeverityFilter: "all",
  valLessonFilter: "",
};

const root = document.getElementById("app-root");
const saveBtn = document.getElementById("btn-save-all");
const dirtyBadge = document.getElementById("dirty-indicator");
const valBadge = document.getElementById("validation-badge");

function hasUnsavedChanges() {
  return (
    state.dirty.catalog ||
    state.dirty.lexicon ||
    state.dirty.overrides ||
    state.dirty.lessons.size > 0
  );
}

function updateDirtyUi() {
  const dirty = hasUnsavedChanges();
  saveBtn.disabled = !dirty;
  dirtyBadge.classList.toggle("hidden", !dirty);
}

function refreshLexiconDatalist() {
  const dl = document.getElementById("lexicon-id-datalist");
  if (!dl || !state.lexicon) return;
  dl.innerHTML = "";
  for (const e of state.lexicon.entries || []) {
    dl.appendChild(el("option", { value: e.id }, `${e.lemma} (${e.translationCs})`));
  }
}

function updateValidationBadge() {
  if (!state.validation) return;
  const { errors, warnings } = state.validation.summary || { errors: 0, warnings: 0 };
  if (errors > 0) {
    valBadge.className = "pill pill-err";
    valBadge.textContent = `${errors} chyb`;
  } else if (warnings > 0) {
    valBadge.className = "pill pill-warn";
    valBadge.textContent = `0 chyb · ${warnings} var.`;
  } else {
    valBadge.className = "pill pill-ok";
    valBadge.textContent = "OK";
  }
}

async function loadAllData() {
  const [catalog, lessonsResp, lexicon, overrides, validation] = await Promise.all([
    apiGet("/api/catalog"),
    apiGet("/api/lessons"),
    apiGet("/api/lexicon"),
    apiGet("/api/overrides"),
    apiGet("/api/validate"),
  ]);
  state.catalog = catalog;
  state.lessonsMeta = lessonsResp.lessons || [];
  state.lexicon = lexicon;
  state.overrides = overrides;
  state.validation = validation;

  const existing = state.lessonsMeta.filter((l) => l.existsOnDisk).map((l) => l.id);
  for (const lid of existing) {
    state.lessonsCache[lid] = await apiGet(`/api/lessons/${lid}`);
  }
  if (!state.lessonsCache[state.activeLessonId] && existing.length > 0) {
    state.activeLessonId = existing[0];
  }
  const ovKeys = Object.keys(state.overrides.overrides || {});
  if (!state.activeOverrideId && ovKeys.length > 0) state.activeOverrideId = ovKeys[0];

  refreshLexiconDatalist();
  updateValidationBadge();
  updateDirtyUi();
  render();
}

async function ensureLessonLoaded(lid) {
  if (state.lessonsCache[lid]) return state.lessonsCache[lid];
  const data = await apiGet(`/api/lessons/${lid}`);
  state.lessonsCache[lid] = data;
  return data;
}

async function saveAllDirty() {
  try {
    if (state.dirty.catalog) {
      await apiPut("/api/catalog", state.catalog);
      state.dirty.catalog = false;
    }
    if (state.dirty.lexicon) {
      await apiPut("/api/lexicon", state.lexicon);
      state.dirty.lexicon = false;
      refreshLexiconDatalist();
    }
    if (state.dirty.overrides) {
      await apiPut("/api/overrides", state.overrides);
      state.dirty.overrides = false;
    }
    for (const lid of [...state.dirty.lessons]) {
      await apiPut(`/api/lessons/${lid}`, state.lessonsCache[lid]);
      state.dirty.lessons.delete(lid);
    }
    updateDirtyUi();
    state.validation = await apiGet("/api/validate");
    updateValidationBadge();
    showToast("Všechny změny uloženy a validovány.", "ok");
    if (state.tab === "validation") render();
  } catch (err) {
    showToast(`Chyba při ukládání: ${err.message}`, "error");
  }
}

function openModal(title, contentNode) {
  document.getElementById("modal-title").textContent = title;
  const body = document.getElementById("modal-body");
  body.innerHTML = "";
  body.appendChild(contentNode);
  document.getElementById("modal-backdrop").classList.remove("hidden");
}

function closeModal() {
  document.getElementById("modal-backdrop").classList.add("hidden");
}

// ==========================================
// TAB 1: KATALOG
// ==========================================
function renderCatalogTab() {
  const existingSet = new Set(state.lessonsMeta.filter((m) => m.existsOnDisk).map((m) => m.id));
  const grid = el("div", { className: "catalog-grid" });

  (state.catalog.lessons || []).forEach((meta) => {
    const exists = existingSet.has(meta.id) || Boolean(state.lessonsCache[meta.id]);
    const titleDeIn = el("input", {
      type: "text",
      className: "input",
      value: meta.titleDe || "",
      onInput: () => {
        meta.titleDe = titleDeIn.value;
        state.dirty.catalog = true;
        updateDirtyUi();
      },
    });
    const titleCsIn = el("input", {
      type: "text",
      className: "input",
      value: meta.titleCs || "",
      onInput: () => {
        meta.titleCs = titleCsIn.value;
        state.dirty.catalog = true;
        updateDirtyUi();
      },
    });
    const subIn = el("input", {
      type: "text",
      className: "input",
      value: meta.subtitleCs || "",
      onInput: () => {
        meta.subtitleCs = subIn.value;
        state.dirty.catalog = true;
        updateDirtyUi();
      },
    });
    const gramIn = el("input", {
      type: "text",
      className: "input",
      value: meta.grammarSummaryCs || "",
      onInput: () => {
        meta.grammarSummaryCs = gramIn.value;
        state.dirty.catalog = true;
        updateDirtyUi();
      },
    });
    const subsIn = el("input", {
      type: "text",
      className: "input",
      value: (meta.subchapterTitlesDe || []).join(" | "),
      onInput: () => {
        meta.subchapterTitlesDe = subsIn.value.split("|").map((s) => s.trim()).filter(Boolean);
        state.dirty.catalog = true;
        updateDirtyUi();
      },
    });
    const availChk = el("input", {
      type: "checkbox",
      checked: Boolean(meta.available),
      disabled: !exists,
      onChange: () => {
        meta.available = availChk.checked;
        if (meta.available && !meta.assetFile) meta.assetFile = `${meta.id}.json`;
        state.dirty.catalog = true;
        updateDirtyUi();
      },
    });

    const actionBtn = exists
      ? el(
          "button",
          {
            type: "button",
            className: "btn btn-sm btn-primary",
            onClick: async () => {
              await ensureLessonLoaded(meta.id);
              state.activeLessonId = meta.id;
              switchTab("lesson");
            },
          },
          "Otevřít v editoru →"
        )
      : el(
          "button",
          {
            type: "button",
            className: "btn btn-sm btn-secondary",
            onClick: async () => {
              try {
                const res = await apiPost(`/api/lessons/${meta.id}/create`, { markAvailable: true });
                state.lessonsCache[meta.id] = res.lesson;
                state.catalog = res.catalog;
                const lm = state.lessonsMeta.find((x) => x.id === meta.id);
                if (lm) lm.existsOnDisk = true;
                state.validation = await apiGet("/api/validate");
                updateValidationBadge();
                showToast(`Vytvořen soubor ${meta.id}.json.`, "ok");
                state.activeLessonId = meta.id;
                switchTab("lesson");
              } catch (err) {
                showToast(err.message, "error");
              }
            },
          },
          "+ Vytvořit soubor lekce"
        );

    grid.appendChild(
      el(
        "div",
        { className: "card stack-sm" },
        el(
          "div",
          { className: "row-between" },
          el(
            "div",
            { className: "row-gap" },
            el("span", { className: "pill pill-primary" }, `L${meta.number} · ${meta.level}`),
            el("strong", { className: "mono" }, meta.id),
            exists
              ? el("span", { className: "pill pill-ok" }, meta.assetFile || `${meta.id}.json`)
              : el("span", { className: "pill pill-muted" }, "jen v katalogu")
          ),
          actionBtn
        ),
        el("div", { className: "grid-2" }, el("div", { className: "field" }, el("label", { className: "field-label" }, "Název DE"), titleDeIn), el("div", { className: "field" }, el("label", { className: "field-label" }, "Název CS"), titleCsIn)),
        el("div", { className: "field" }, el("label", { className: "field-label" }, "Podtitul CS"), subIn),
        el("div", { className: "field" }, el("label", { className: "field-label" }, "Shrnutí gramatiky"), gramIn),
        el("div", { className: "field" }, el("label", { className: "field-label" }, "Názvy 5 uzlů (A–E oddělené |)"), subsIn),
        el("div", { className: "row-between" }, el("label", { className: "check-inline" }, availChk, "Dostupná v aplikaci (available)"), el("span", { className: "muted mono" }, meta.assetFile || "—"))
      )
    );
  });

  return el("div", { className: "stack-md" }, grid);
}

// ==========================================
// TAB 2: LEKCE
// ==========================================
function getLessonStepsRef(lesson) {
  if (state.activeContainer === "maintenancePool") {
    if (!Array.isArray(lesson.maintenancePool)) lesson.maintenancePool = [];
    return { list: lesson.maintenancePool, subId: "maintenancePool", passObj: null };
  }
  if (state.activeContainer === "testOutExercises") {
    if (!Array.isArray(lesson.testOutExercises)) lesson.testOutExercises = [];
    return { list: lesson.testOutExercises, subId: "testOutExercises", passObj: null };
  }
  const sub = (lesson.subchapters || []).find((s) => s.code === state.activeContainer) || lesson.subchapters?.[0];
  if (!sub) return { list: [], subId: "", passObj: null };
  const pass = (sub.passes || []).find((p) => p.passNumber === state.activePassNum) || sub.passes?.[0];
  if (!pass) return { list: [], subId: sub.id, passObj: null };
  if (!Array.isArray(pass.steps) || (pass.steps.length === 0 && Array.isArray(pass.exercises) && pass.exercises.length > 0)) {
    pass.steps = pass.exercises || [];
  }
  if (!Array.isArray(pass.steps)) pass.steps = [];
  return { list: pass.steps, subId: sub.id, passObj: pass };
}

function nextSequentialStepId(lessonNum, container, passNum, stepsList) {
  const pref =
    container === "maintenancePool"
      ? `l${String(lessonNum).padStart(2, "0")}_maint_`
      : container === "testOutExercises"
      ? `l${String(lessonNum).padStart(2, "0")}_testout_`
      : `l${String(lessonNum).padStart(2, "0")}_${container.toLowerCase()}_${
          passNum === 1 ? "b" : passNum === 2 ? "s" : "g"
        }_s`;
  let maxN = 0;
  for (const s of stepsList) {
    if (typeof s.id === "string" && s.id.startsWith(pref)) {
      const tail = parseInt(s.id.slice(pref.length), 10);
      if (Number.isFinite(tail) && tail > maxN) maxN = tail;
    }
  }
  return `${pref}${String(maxN + 1).padStart(2, "0")}`;
}

function renderLessonTab() {
  const loadedIds = Object.keys(state.lessonsCache).sort();
  if (loadedIds.length === 0) {
    return el("div", { className: "card" }, "Žádný soubor lekce zatím není vytvořen. Založ lekci v záložce Katalog.");
  }
  const lesson = state.lessonsCache[state.activeLessonId] || state.lessonsCache[loadedIds[0]];
  const markLessonDirty = () => {
    state.dirty.lessons.add(lesson.id);
    updateDirtyUi();
  };

  const lessonSel = el(
    "select",
    {
      className: "select",
      style: "max-width: 340px",
      onChange: () => {
        state.activeLessonId = lessonSel.value;
        state.activeStepIndex = 0;
        state.activeVocabIndex = 0;
        state.activeGrammarIndex = 0;
        render();
      },
    },
    loadedIds.map((lid) => {
      const l = state.lessonsCache[lid];
      return el("option", { value: lid, selected: lid === lesson.id }, `L${l.number} · ${l.titleDe} (${l.titleCs})`);
    })
  );

  const subTabs = ["steps", "vocab", "grammar"].map((st) => {
    const lbl =
      st === "steps"
        ? "Cvičení a průchody"
        : st === "vocab"
        ? `Slovíčka (${(lesson.vocabulary || []).length})`
        : `Gramatika (${(lesson.grammar || []).length})`;
    return el(
      "button",
      {
        type: "button",
        className: `btn btn-sm ${state.lessonSubTab === st ? "btn-primary" : "btn-outline"}`,
        onClick: () => {
          state.lessonSubTab = st;
          render();
        },
      },
      lbl
    );
  });

  const headerBar = el("div", { className: "subnav card" }, el("strong", {}, "Aktivní lekce:"), lessonSel, ...subTabs);

  if (state.lessonSubTab === "vocab") {
    return el("div", {}, headerBar, renderLessonVocabView(lesson, markLessonDirty));
  }
  if (state.lessonSubTab === "grammar") {
    return el("div", {}, headerBar, renderLessonGrammarView(lesson, markLessonDirty));
  }

  // Sub-tab: Steps
  const containers = [
    ["A", "Vlajka A"],
    ["B", "Vlajka B"],
    ["C", "Vlajka C"],
    ["D", "Vlajka D"],
    ["E", "Stan E"],
    ["maintenancePool", `Údržba (${(lesson.maintenancePool || []).length})`],
    ["testOutExercises", `Test-out (${(lesson.testOutExercises || []).length})`],
  ];

  const containerBar = el(
    "div",
    { className: "subnav" },
    containers.map(([code, lbl]) =>
      el(
        "button",
        {
          type: "button",
          className: `btn btn-sm ${state.activeContainer === code ? "btn-secondary" : "btn-outline"}`,
          onClick: () => {
            state.activeContainer = code;
            state.activeStepIndex = 0;
            render();
          },
        },
        lbl
      )
    )
  );

  const { list: stepsList, passObj } = getLessonStepsRef(lesson);
  const isFlagOrTent = ["A", "B", "C", "D", "E"].includes(state.activeContainer);

  const passBar = isFlagOrTent
    ? el(
        "div",
        { className: "subnav" },
        [1, 2, 3].map((pn) => {
          const names = { 1: "1 · Bronz", 2: "2 · Stříbro", 3: "3 · Zlato" };
          return el(
            "button",
            {
              type: "button",
              className: `btn btn-sm ${state.activePassNum === pn ? "btn-primary" : "btn-outline"}`,
              onClick: () => {
                state.activePassNum = pn;
                state.activeStepIndex = 0;
                render();
              },
            },
            names[pn]
          );
        }),
        passObj
          ? (() => {
              const hasBlockSizes = passObj.blockSizes && Object.keys(passObj.blockSizes).length > 0;
              const introCount = stepsList.filter((s) => s.type === "VOCAB_INTRO" || s.type === "GRAMMAR_INTRO").length;
              const effSize = hasBlockSizes
                ? introCount + Object.values(passObj.blockSizes).reduce((acc, v) => acc + (parseInt(v, 10) || 0), 0)
                : (passObj.sessionSize || stepsList.length);
              const sizeLabel = effSize < stepsList.length
                ? `${stepsList.length} v poolu · relace ${effSize} kroků · ${passObj.xpReward} XP`
                : `${stepsList.length} kroků · ${passObj.xpReward} XP`;
              const sessSizeIn = el("input", {
                type: "number",
                className: "input",
                style: "width:90px",
                title: "Cílový počet kroků v jedné relaci (sessionSize)",
                placeholder: "vše",
                value: passObj.sessionSize ?? "",
                onChange: () => {
                  const n = parseInt(sessSizeIn.value, 10);
                  if (Number.isFinite(n) && n > 0) passObj.sessionSize = n;
                  else delete passObj.sessionSize;
                  markDirty();
                  render();
                },
              });
              const blockSizesIn = el("input", {
                type: "text",
                className: "input mono",
                style: "width:210px",
                title: "Rozměry procvičovacích bloků (např. b1=5, b2=5)",
                placeholder: "b1=5, b2=5…",
                value: Object.entries(passObj.blockSizes || {}).map(([k, v]) => `${k}=${v}`).join(", "),
                onChange: () => {
                  const parsed = {};
                  blockSizesIn.value.split(",").map((x) => x.trim()).filter(Boolean).forEach((pair) => {
                    const [k, v] = pair.split("=").map((p) => p.trim());
                    const num = parseInt(v, 10);
                    if (k && Number.isFinite(num) && num > 0) parsed[k] = num;
                  });
                  if (Object.keys(parsed).length) passObj.blockSizes = parsed;
                  else delete passObj.blockSizes;
                  markDirty();
                  render();
                },
              });
              return el(
                "div",
                { className: "row-gap" },
                el("span", { className: "pill pill-primary" }, sizeLabel),
                !hasBlockSizes ? el("label", { className: "row-gap muted" }, "Relace:", sessSizeIn) : null,
                el("label", { className: "row-gap muted" }, "Bloky:", blockSizesIn)
              );
            })()
          : null
      )
    : (() => {
        const isMaint = state.activeContainer === "maintenancePool";
        const field = isMaint ? "maintenanceSessionSize" : "testOutSessionSize";
        const poolSessIn = el("input", {
          type: "number",
          className: "input",
          style: "width:90px",
          value: lesson[field] ?? "",
          placeholder: isMaint ? "12" : "20",
          onChange: () => {
            const n = parseInt(poolSessIn.value, 10);
            if (Number.isFinite(n) && n > 0) lesson[field] = n;
            else delete lesson[field];
            markDirty();
            render();
          },
        });
        return el(
          "div",
          { className: "subnav" },
          el("span", { className: "pill pill-primary" }, `${stepsList.length} úloh v poolu · relace ${lesson[field] || stepsList.length}`),
          el("label", { className: "row-gap muted" }, "Cíl relace:", poolSessIn)
        );
      })();

  if (state.activeStepIndex >= stepsList.length) state.activeStepIndex = Math.max(0, stepsList.length - 1);

  const searchIn = el("input", {
    type: "text",
    className: "input",
    placeholder: "Hledat ID / text…",
    value: state.stepSearch,
    onInput: () => {
      state.stepSearch = searchIn.value;
      renderStepList();
    },
  });
  const typeFilter = el(
    "select",
    {
      className: "select",
      onChange: () => {
        state.stepTypeFilter = typeFilter.value;
        renderStepList();
      },
    },
    el("option", { value: "" }, "Všechny typy"),
    EXERCISE_TYPES.map((t) => el("option", { value: t, selected: state.stepTypeFilter === t }, t))
  );

  const newTypeSel = el(
    "select",
    { className: "select" },
    EXERCISE_TYPES.map((t) => el("option", { value: t, selected: t === "MULTIPLE_CHOICE" }, t))
  );

  const listScroll = el("div", { className: "scroll-list" });
  const detailHost = el("div", { className: "stack-md" });

  function renderStepDetail() {
    const step = stepsList[state.activeStepIndex];
    if (!step) {
      detailHost.innerHTML = "";
      detailHost.appendChild(el("div", { className: "card muted" }, "V této sadě nejsou žádné kroky. Přidej první krok vlevo."));
      return;
    }
    renderStepEditor(
      detailHost,
      step,
      {
        grammarSections: lesson.grammar || [],
        lexiconEntries: state.lexicon?.entries || [],
        overridesMap: state.overrides?.overrides || {},
      },
      {
        onMutate: () => {
          markLessonDirty();
          renderStepList();
        },
        onReplaceStep: (newObj) => {
          stepsList[state.activeStepIndex] = newObj;
          markLessonDirty();
          renderStepList();
          renderStepDetail();
        },
      }
    );
  }

  function renderStepList() {
    listScroll.innerHTML = "";
    const q = state.stepSearch.trim().toLowerCase();
    stepsList.forEach((st, idx) => {
      if (state.stepTypeFilter && st.type !== state.stepTypeFilter) return;
      const summary = st.titleCs || st.promptCs || st.targetSentenceDe || st.audioTextDe || "";
      if (q && !`${st.id} ${st.type} ${summary}`.toLowerCase().includes(q)) return;

      const isActive = idx === state.activeStepIndex;
      listScroll.appendChild(
        el(
          "div",
          {
            className: `list-item ${isActive ? "active" : ""}`,
            onClick: () => {
              state.activeStepIndex = idx;
              renderStepList();
              renderStepDetail();
            },
          },
          el(
            "div",
            { className: "row-between" },
            el("span", { className: "mono" }, `${idx + 1}. ${st.id || "bez-id"}`),
            el("span", { className: "pill pill-muted" }, st.type)
          ),
          el("div", { className: "muted", style: "font-size:12px" }, summary.slice(0, 75) || "—"),
          isActive
            ? el(
                "div",
                { className: "row-gap", style: "margin-top:4px" },
                el("button", { type: "button", className: "btn btn-xs btn-outline", disabled: idx === 0, onClick: (e) => { e.stopPropagation(); [stepsList[idx - 1], stepsList[idx]] = [stepsList[idx], stepsList[idx - 1]]; state.activeStepIndex = idx - 1; markLessonDirty(); renderStepList(); renderStepDetail(); } }, "↑"),
                el("button", { type: "button", className: "btn btn-xs btn-outline", disabled: idx === stepsList.length - 1, onClick: (e) => { e.stopPropagation(); [stepsList[idx + 1], stepsList[idx]] = [stepsList[idx], stepsList[idx + 1]]; state.activeStepIndex = idx + 1; markLessonDirty(); renderStepList(); renderStepDetail(); } }, "↓"),
                el("button", { type: "button", className: "btn btn-xs btn-outline", onClick: (e) => { e.stopPropagation(); const copy = cloneJson(st); copy.id = nextSequentialStepId(lesson.number, state.activeContainer, state.activePassNum, stepsList); stepsList.splice(idx + 1, 0, copy); state.activeStepIndex = idx + 1; markLessonDirty(); renderStepList(); renderStepDetail(); } }, "Duplikovat"),
                el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: (e) => { e.stopPropagation(); if (!confirm(`Smazat krok ${st.id}?`)) return; stepsList.splice(idx, 1); state.activeStepIndex = Math.max(0, Math.min(idx, stepsList.length - 1)); markLessonDirty(); renderStepList(); renderStepDetail(); } }, "Smazat")
              )
            : null
        )
      );
    });
  }

  renderStepList();
  renderStepDetail();

  const leftPane = el(
    "div",
    { className: "list-pane" },
    el("div", { className: "row-gap" }, searchIn, typeFilter),
    el(
      "div",
      { className: "row-gap" },
      newTypeSel,
      el(
        "button",
        {
          type: "button",
          className: "btn btn-sm btn-primary",
          onClick: () => {
            const newId = nextSequentialStepId(lesson.number, state.activeContainer, state.activePassNum, stepsList);
            const firstGram = lesson.grammar?.[0]?.id || "";
            const created = createStarterStep(newTypeSel.value, newId, firstGram);
            stepsList.push(created);
            state.activeStepIndex = stepsList.length - 1;
            markLessonDirty();
            renderStepList();
            renderStepDetail();
          },
        },
        "+ Přidat krok"
      )
    ),
    listScroll
  );

  return el("div", {}, headerBar, containerBar, passBar, el("div", { className: "split-layout" }, leftPane, detailHost));
}

function renderLessonVocabView(lesson, markLessonDirty) {
  if (!Array.isArray(lesson.vocabulary)) lesson.vocabulary = [];
  const items = lesson.vocabulary;
  if (state.activeVocabIndex >= items.length) state.activeVocabIndex = Math.max(0, items.length - 1);

  const searchIn = el("input", {
    type: "text",
    className: "input",
    placeholder: "Hledat slovíčko…",
    value: state.vocabSearch,
    onInput: () => {
      state.vocabSearch = searchIn.value;
      renderList();
    },
  });
  const listScroll = el("div", { className: "scroll-list" });
  const detailHost = el("div", { className: "card stack-md" });

  function renderDetail() {
    detailHost.innerHTML = "";
    const v = items[state.activeVocabIndex];
    if (!v) {
      detailHost.textContent = "Žádné slovíčko v lekci.";
      return;
    }
    const mk = (lbl, key, isSelect = false, opts = []) => {
      const inp = isSelect
        ? el(
            "select",
            {
              className: "select",
              onChange: () => {
                if (inp.value) v[key] = inp.value;
                else delete v[key];
                markLessonDirty();
                renderList();
              },
            },
            opts.map((o) => el("option", { value: o, selected: (v[key] || "") === o }, o || "—"))
          )
        : el("input", {
            type: "text",
            className: "input",
            value: v[key] || "",
            onInput: () => {
              if (inp.value) v[key] = inp.value;
              else if (["article", "plural", "exampleDe", "exampleCs"].includes(key)) delete v[key];
              else v[key] = "";
              markLessonDirty();
              renderList();
            },
          });
      return el("div", { className: "field" }, el("label", { className: "field-label" }, lbl), inp);
    };

    detailHost.append(
      el(
        "div",
        { className: "row-between" },
        el("strong", {}, `Úprava slovíčka (${v.id})`),
        el(
          "div",
          { className: "row-gap" },
          el("button", { type: "button", className: "btn btn-sm btn-outline", onClick: () => speakDe([v.article, v.german].filter(Boolean).join(" ")) }, "🔊 Vyslovit"),
          el("button", { type: "button", className: "btn btn-sm btn-danger-ghost", onClick: () => { items.splice(state.activeVocabIndex, 1); state.activeVocabIndex = Math.max(0, state.activeVocabIndex - 1); markLessonDirty(); renderList(); renderDetail(); } }, "Smazat")
        )
      ),
      el("div", { className: "grid-3" }, mk("ID", "id"), mk("Podkapitola", "subchapterCode", true, ["A", "B", "C", "D"]), mk("Slovní druh", "partOfSpeech", true, POS_OPTIONS)),
      el("div", { className: "grid-3" }, mk("Člen", "article", true, ["", "der", "die", "das", "die (pl.)"]), mk("Německy", "german"), mk("Množné číslo", "plural")),
      mk("Český překlad", "czech"),
      el("div", { className: "grid-2" }, mk("Příklad DE", "exampleDe"), mk("Příklad CS", "exampleCs"))
    );
  }

  function renderList() {
    listScroll.innerHTML = "";
    const q = state.vocabSearch.trim().toLowerCase();
    items.forEach((v, idx) => {
      if (q && !`${v.id} ${v.german} ${v.czech}`.toLowerCase().includes(q)) return;
      listScroll.appendChild(
        el(
          "div",
          {
            className: `list-item ${idx === state.activeVocabIndex ? "active" : ""}`,
            onClick: () => {
              state.activeVocabIndex = idx;
              renderList();
              renderDetail();
            },
          },
          el("div", { className: "row-between" }, el("strong", {}, [v.article, v.german].filter(Boolean).join(" ")), el("span", { className: "pill pill-muted" }, `Vlajka ${v.subchapterCode || "A"}`)),
          el("div", { className: "muted" }, v.czech || "")
        )
      );
    });
  }

  renderList();
  renderDetail();

  const leftPane = el(
    "div",
    { className: "list-pane" },
    searchIn,
    el(
      "button",
      {
        type: "button",
        className: "btn btn-sm btn-primary",
        onClick: () => {
          const nextNum = items.length + 1;
          items.push({
            id: `v${String(lesson.number).padStart(2, "0")}_${String(nextNum).padStart(2, "0")}`,
            lessonNumber: lesson.number,
            subchapterCode: "A",
            german: "",
            czech: "",
            partOfSpeech: "podstatné jméno",
          });
          state.activeVocabIndex = items.length - 1;
          markLessonDirty();
          renderList();
          renderDetail();
        },
      },
      "+ Přidat slovíčko"
    ),
    listScroll
  );

  return el("div", { className: "split-layout" }, leftPane, detailHost);
}

function renderLessonGrammarView(lesson, markLessonDirty) {
  if (!Array.isArray(lesson.grammar)) lesson.grammar = [];
  const items = lesson.grammar;
  if (state.activeGrammarIndex >= items.length) state.activeGrammarIndex = Math.max(0, items.length - 1);

  const listScroll = el("div", { className: "scroll-list" });
  const detailHost = el("div", { className: "card stack-md" });

  function renderDetail() {
    detailHost.innerHTML = "";
    const g = items[state.activeGrammarIndex];
    if (!g) {
      detailHost.textContent = "Žádná gramatická sekce.";
      return;
    }
    const idIn = el("input", { type: "text", className: "input mono", value: g.id || "", onInput: () => { g.id = idIn.value.trim(); markLessonDirty(); renderList(); } });
    const titleIn = el("input", { type: "text", className: "input", value: g.titleCs || "", onInput: () => { g.titleCs = titleIn.value; markLessonDirty(); renderList(); } });
    const sumIn = el("textarea", { className: "textarea", rows: 2, value: g.summaryCs || "", onInput: () => { g.summaryCs = sumIn.value; markLessonDirty(); } });
    const rulesIn = el("textarea", {
      className: "textarea",
      rows: 5,
      value: (g.rulesCs || []).join("\n"),
      onInput: () => {
        g.rulesCs = rulesIn.value.split(/\r?\n/).map((s) => s.trim()).filter(Boolean);
        markLessonDirty();
      },
    });
    const exIn = el("textarea", {
      className: "textarea",
      rows: 4,
      value: (g.examples || []).map((e) => `${e.de} | ${e.cs}`).join("\n"),
      onInput: () => {
        g.examples = exIn.value
          .split(/\r?\n/)
          .map((line) => line.trim())
          .filter(Boolean)
          .map((line) => {
            const [de, cs = ""] = line.split("|").map((s) => s.trim());
            return { de, cs };
          });
        markLessonDirty();
      },
    });

    const tablesTa = el("textarea", {
      className: "textarea mono",
      rows: 6,
      value: JSON.stringify(g.tables || [], null, 2),
      onInput: () => {
        try {
          g.tables = tablesTa.value.trim() ? JSON.parse(tablesTa.value) : [];
          markLessonDirty();
        } catch {
          // Wait until valid JSON
        }
      },
    });

    detailHost.append(
      el(
        "div",
        { className: "row-between" },
        el("strong", {}, `Gramatická sekce (${g.id})`),
        el("button", { type: "button", className: "btn btn-sm btn-danger-ghost", onClick: () => { items.splice(state.activeGrammarIndex, 1); state.activeGrammarIndex = Math.max(0, state.activeGrammarIndex - 1); markLessonDirty(); renderList(); renderDetail(); } }, "Smazat")
      ),
      el("div", { className: "grid-2" }, el("div", { className: "field" }, el("label", { className: "field-label" }, "ID (grammarRefId)"), idIn), el("div", { className: "field" }, el("label", { className: "field-label" }, "Název sekce"), titleIn)),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Shrnutí"), sumIn),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Pravidla (1 bod na řádek)"), rulesIn),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Příklady (DE | CS, 1 na řádek)"), exIn),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Tabulky (JSON)"), tablesTa)
    );
  }

  function renderList() {
    listScroll.innerHTML = "";
    items.forEach((g, idx) => {
      listScroll.appendChild(
        el(
          "div",
          {
            className: `list-item ${idx === state.activeGrammarIndex ? "active" : ""}`,
            onClick: () => {
              state.activeGrammarIndex = idx;
              renderList();
              renderDetail();
            },
          },
          el("div", { className: "mono" }, g.id),
          el("div", {}, g.titleCs || "")
        )
      );
    });
  }

  renderList();
  renderDetail();

  const leftPane = el(
    "div",
    { className: "list-pane" },
    el(
      "button",
      {
        type: "button",
        className: "btn btn-sm btn-primary",
        onClick: () => {
          items.push({
            id: `l${String(lesson.number).padStart(2, "0")}_g_tema${items.length + 1}`,
            lessonNumber: lesson.number,
            titleCs: "Nové gramatické téma",
            summaryCs: "",
            rulesCs: [],
            tables: [],
            examples: [],
          });
          state.activeGrammarIndex = items.length - 1;
          markLessonDirty();
          renderList();
          renderDetail();
        },
      },
      "+ Přidat gramatiku"
    ),
    listScroll
  );

  return el("div", { className: "split-layout" }, leftPane, detailHost);
}

// ==========================================
// TAB 3: LEXIKON
// ==========================================
function renderLexiconTab() {
  const entries = state.lexicon.entries || [];
  if (state.activeLexIndex >= entries.length) state.activeLexIndex = Math.max(0, entries.length - 1);

  const markLexDirty = () => {
    state.dirty.lexicon = true;
    refreshLexiconDatalist();
    updateDirtyUi();
  };

  const searchIn = el("input", {
    type: "text",
    className: "input",
    placeholder: "Hledat lemma, tvar, ID nebo CS…",
    value: state.lexSearch,
    onInput: () => {
      state.lexSearch = searchIn.value;
      renderList();
    },
  });
  const lessonFilter = el(
    "select",
    {
      className: "select",
      onChange: () => {
        state.lexLessonFilter = lessonFilter.value;
        renderList();
      },
    },
    el("option", { value: "" }, "Všechny lekce"),
    Array.from({ length: 16 }, (_, i) => i + 1).map((n) =>
      el("option", { value: String(n), selected: state.lexLessonFilter === String(n) }, `L${n}`)
    )
  );

  const listScroll = el("div", { className: "scroll-list" });
  const detailHost = el("div", { className: "card stack-md" });

  function renderDetail() {
    detailHost.innerHTML = "";
    const e = entries[state.activeLexIndex];
    if (!e) {
      detailHost.textContent = "Žádný záznam v lexikonu.";
      return;
    }
    const idIn = el("input", { type: "text", className: "input mono", value: e.id || "", onInput: () => { e.id = idIn.value.trim(); markLexDirty(); renderList(); } });
    const lemmaIn = el("input", { type: "text", className: "input", value: e.lemma || "", onInput: () => { e.lemma = lemmaIn.value; markLexDirty(); renderList(); } });
    const posSel = el(
      "select",
      {
        className: "select",
        onChange: () => {
          e.partOfSpeech = posSel.value;
          markLexDirty();
        },
      },
      [...new Set([...POS_OPTIONS, e.partOfSpeech].filter(Boolean))].map((p) =>
        el("option", { value: p, selected: p === e.partOfSpeech }, p)
      )
    );
    const artSel = el(
      "select",
      {
        className: "select",
        onChange: () => {
          if (artSel.value) e.article = artSel.value;
          else delete e.article;
          markLexDirty();
        },
      },
      ["", "der", "die", "das"].map((a) => el("option", { value: a, selected: (e.article || "") === a }, a || "— bez členu —"))
    );
    const pluralIn = el("input", { type: "text", className: "input", value: e.plural || "", onInput: () => { if (pluralIn.value) e.plural = pluralIn.value; else delete e.plural; markLexDirty(); } });
    const introIn = el("input", { type: "number", className: "input", min: "1", max: "16", value: e.introducedInLesson || 1, onInput: () => { e.introducedInLesson = parseInt(introIn.value, 10) || 1; markLexDirty(); renderList(); } });
    const transIn = el("input", { type: "text", className: "input", value: e.translationCs || "", onInput: () => { e.translationCs = transIn.value; markLexDirty(); renderList(); } });
    const surfIn = el("textarea", {
      className: "textarea mono",
      rows: 3,
      value: (e.surfaceForms || []).join(", "),
      onInput: () => {
        e.surfaceForms = surfIn.value.split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
        markLexDirty();
      },
    });

    if (!Array.isArray(e.morphology)) e.morphology = [];
    const morphHost = el("div", { className: "stack-xs" });
    const redrawMorph = () => {
      morphHost.innerHTML = "";
      e.morphology.forEach((m, idx) => {
        const minIn = el("input", { type: "number", className: "input", style: "max-width:85px", min: "1", max: "16", value: m.minLesson || 1, onInput: () => { m.minLesson = parseInt(minIn.value, 10) || 1; markLexDirty(); } });
        const lblIn = el("input", { type: "text", className: "input", placeholder: "Štítek CS", value: m.labelCs || "", onInput: () => { m.labelCs = lblIn.value; markLexDirty(); } });
        const valIn = el("input", { type: "text", className: "input", placeholder: "Hodnota", value: m.value || "", onInput: () => { m.value = valIn.value; markLexDirty(); } });
        const delBtn = el("button", { type: "button", className: "btn btn-xs btn-danger-ghost", onClick: () => { e.morphology.splice(idx, 1); redrawMorph(); markLexDirty(); } }, "×");
        morphHost.appendChild(el("div", { className: "row-gap" }, minIn, lblIn, valIn, delBtn));
      });
    };
    redrawMorph();

    detailHost.append(
      el(
        "div",
        { className: "row-between" },
        el("strong", {}, `Heslo lexikonu (${e.id})`),
        el(
          "div",
          { className: "row-gap" },
          el("button", { type: "button", className: "btn btn-sm btn-outline", onClick: () => speakDe([e.article, e.lemma].filter(Boolean).join(" ")) }, "🔊 Vyslovit"),
          el("button", { type: "button", className: "btn btn-sm btn-danger-ghost", onClick: () => { if (!confirm(`Smazat heslo ${e.id}?`)) return; entries.splice(state.activeLexIndex, 1); state.activeLexIndex = Math.max(0, state.activeLexIndex - 1); markLexDirty(); renderList(); renderDetail(); } }, "Smazat")
        )
      ),
      el("div", { className: "grid-3" }, el("div", { className: "field" }, el("label", { className: "field-label" }, "ID"), idIn), el("div", { className: "field" }, el("label", { className: "field-label" }, "Lemma"), lemmaIn), el("div", { className: "field" }, el("label", { className: "field-label" }, "Slovní druh"), posSel)),
      el("div", { className: "grid-3" }, el("div", { className: "field" }, el("label", { className: "field-label" }, "Člen"), artSel), el("div", { className: "field" }, el("label", { className: "field-label" }, "Množné číslo"), pluralIn), el("div", { className: "field" }, el("label", { className: "field-label" }, "Zavedeno v lekci"), introIn)),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Český překlad"), transIn),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Ohýbané tvary pro klikatelný překlad (surfaceForms, oddělené čárkou)"), surfIn),
      el("div", { className: "field-label" }, "Progresivní morfologické řádky (odemykají se podle minLesson):"),
      morphHost,
      el("button", { type: "button", className: "btn btn-sm btn-outline", onClick: () => { e.morphology.push({ minLesson: 1, labelCs: "", value: "" }); redrawMorph(); markLexDirty(); } }, "+ Přidat morfologický řádek")
    );
  }

  function renderList() {
    listScroll.innerHTML = "";
    const q = state.lexSearch.trim().toLowerCase();
    entries.forEach((e, idx) => {
      if (state.lexLessonFilter && String(e.introducedInLesson) !== state.lexLessonFilter) return;
      if (q && !`${e.id} ${e.lemma} ${e.translationCs} ${(e.surfaceForms || []).join(" ")}`.toLowerCase().includes(q)) return;
      listScroll.appendChild(
        el(
          "div",
          {
            className: `list-item ${idx === state.activeLexIndex ? "active" : ""}`,
            onClick: () => {
              state.activeLexIndex = idx;
              renderList();
              renderDetail();
            },
          },
          el("div", { className: "row-between" }, el("strong", {}, [e.article, e.lemma].filter(Boolean).join(" ")), el("span", { className: "pill pill-muted" }, `L${e.introducedInLesson}`)),
          el("div", { className: "muted", style: "font-size:12px" }, `${e.id} · ${e.translationCs}`)
        )
      );
    });
  }

  renderList();
  renderDetail();

  const leftPane = el(
    "div",
    { className: "list-pane" },
    el("div", { className: "row-gap" }, searchIn, lessonFilter),
    el(
      "button",
      {
        type: "button",
        className: "btn btn-sm btn-primary",
        onClick: () => {
          entries.push({
            id: `lex_nove_${entries.length + 1}`,
            lemma: "",
            partOfSpeech: "podstatné jméno",
            translationCs: "",
            introducedInLesson: 1,
            surfaceForms: [],
            morphology: [],
          });
          state.activeLexIndex = entries.length - 1;
          markLexDirty();
          renderList();
          renderDetail();
        },
      },
      "+ Nové heslo v lexikonu"
    ),
    listScroll
  );

  return el("div", { className: "split-layout" }, leftPane, detailHost);
}

// ==========================================
// TAB 4: ANSWER OVERRIDES
// ==========================================
function findExerciseAcrossLessons(exId) {
  for (const l of Object.values(state.lessonsCache)) {
    for (const sub of l.subchapters || []) {
      for (const p of sub.passes || []) {
        const hit = (p.steps || p.exercises || []).find((s) => s.id === exId);
        if (hit) return { lessonId: l.id, exercise: hit };
      }
    }
    for (const pool of ["maintenancePool", "testOutExercises"]) {
      const hit = (l[pool] || []).find((s) => s.id === exId);
      if (hit) return { lessonId: l.id, exercise: hit };
    }
  }
  return null;
}

function renderOverridesTab() {
  if (!state.overrides.overrides) state.overrides.overrides = {};
  const map = state.overrides.overrides;

  const markOvDirty = () => {
    state.overrides.updatedAt = new Date().toISOString().slice(0, 10);
    state.dirty.overrides = true;
    updateDirtyUi();
  };

  const newIdIn = el("input", { type: "text", className: "input mono", placeholder: "ID úlohy (např. l01_a_s_s02)" });
  const listScroll = el("div", { className: "scroll-list" });
  const detailHost = el("div", { className: "card stack-md" });

  function renderDetail() {
    detailHost.innerHTML = "";
    const eid = state.activeOverrideId;
    if (!eid || !(eid in map)) {
      detailHost.textContent = "Vyber nebo přidej override vlevo.";
      return;
    }
    const found = findExerciseAcrossLessons(eid);
    const patsTa = el("textarea", {
      className: "textarea mono",
      rows: 5,
      value: (map[eid] || []).join("\n"),
      onInput: () => {
        map[eid] = patsTa.value.split(/\r?\n/).map((s) => s.trim()).filter(Boolean);
        markOvDirty();
      },
    });

    const testIn = el("input", { type: "text", className: "input", placeholder: "Testovací vstup uživatele…" });
    const strictChk = el("input", { type: "checkbox" });
    const resBox = el("div", { className: "tester-result muted" }, "Klikni na Otestovat se sloučenými odpověďmi (základ + override).");
    const runOvTest = async () => {
      try {
        const baseAns = found?.exercise?.acceptableAnswers || [];
        const res = await apiPost("/api/evaluate-template", {
          patterns: baseAns,
          extraOverrides: map[eid] || [],
          userInput: testIn.value,
          strictUmlauts: strictChk.checked,
        });
        resBox.className = `tester-result status-${res.status}`;
        resBox.textContent = `${res.status.toUpperCase()} (${res.expandedCount} variant) · shoda/očekáváno: ${res.matchedOrExpected}`;
      } catch (e) {
        showToast(e.message, "error");
      }
    };

    detailHost.append(
      el(
        "div",
        { className: "row-between" },
        el("strong", { className: "mono" }, eid),
        el("button", { type: "button", className: "btn btn-sm btn-danger-ghost", onClick: () => { delete map[eid]; state.activeOverrideId = Object.keys(map)[0] || ""; markOvDirty(); renderList(); renderDetail(); } }, "Smazat override")
      ),
      found
        ? el(
            "div",
            { className: "subcard" },
            el("div", { className: "subcard-title" }, `Propojená úloha (${found.lessonId})`),
            el("div", {}, found.exercise.promptCs || ""),
            found.exercise.sourceText ? el("div", { className: "mono" }, `Zdroj: ${found.exercise.sourceText}`) : null,
            el("div", { className: "muted mono" }, `Základní odpovědi: ${(found.exercise.acceptableAnswers || []).join(" | ")}`)
          )
        : el("div", { className: "inline-warn" }, "Úloha s tímto ID nebyla nalezena v načtených lekcích."),
      el("div", { className: "field" }, el("label", { className: "field-label" }, "Dodatečné uznávané šablony (1 na řádek)"), patsTa),
      el(
        "div",
        { className: "subcard" },
        el("div", { className: "subcard-title" }, "Tester sloučených odpovědí"),
        el("div", { className: "row-gap" }, testIn, el("label", { className: "check-inline" }, strictChk, "Zlato/Stan"), el("button", { type: "button", className: "btn btn-sm btn-secondary", onClick: runOvTest }, "Otestovat")),
        resBox
      )
    );
  }

  function renderList() {
    listScroll.innerHTML = "";
    for (const eid of Object.keys(map)) {
      listScroll.appendChild(
        el(
          "div",
          {
            className: `list-item ${eid === state.activeOverrideId ? "active" : ""}`,
            onClick: () => {
              state.activeOverrideId = eid;
              renderList();
              renderDetail();
            },
          },
          el("strong", { className: "mono" }, eid),
          el("div", { className: "muted", style: "font-size:12px" }, `${(map[eid] || []).length} šablon`)
        )
      );
    }
  }

  renderList();
  renderDetail();

  const leftPane = el(
    "div",
    { className: "list-pane" },
    el("div", { className: "row-between" }, el("strong", {}, `Verze ${state.overrides.version || 1}`), el("span", { className: "muted" }, state.overrides.updatedAt || "")),
    el(
      "div",
      { className: "row-gap" },
      newIdIn,
      el(
        "button",
        {
          type: "button",
          className: "btn btn-sm btn-primary",
          onClick: () => {
            const id = newIdIn.value.trim();
            if (!id) return;
            if (!(id in map)) map[id] = [];
            state.activeOverrideId = id;
            newIdIn.value = "";
            markOvDirty();
            renderList();
            renderDetail();
          },
        },
        "+ Přidat"
      )
    ),
    listScroll
  );

  return el("div", { className: "split-layout" }, leftPane, detailHost);
}

// ==========================================
// TAB 5: VALIDACE & TESTY
// ==========================================
function jumpToIssue(issue) {
  if (!issue.lessonId || !state.lessonsCache[issue.lessonId]) {
    switchTab("catalog");
    return;
  }
  state.activeLessonId = issue.lessonId;
  state.lessonSubTab = "steps";
  if (issue.subchapterId === "maintenancePool" || issue.subchapterId === "testOutExercises") {
    state.activeContainer = issue.subchapterId;
  } else if (issue.subchapterId) {
    const code = issue.subchapterId.slice(-1).toUpperCase();
    if (["A", "B", "C", "D", "E"].includes(code)) state.activeContainer = code;
  }
  if (issue.passNumber) state.activePassNum = issue.passNumber;
  const lesson = state.lessonsCache[issue.lessonId];
  const { list } = getLessonStepsRef(lesson);
  const idx = issue.stepId ? list.findIndex((s) => s.id === issue.stepId) : -1;
  state.activeStepIndex = idx >= 0 ? idx : 0;
  switchTab("lesson");
}

function openQuickLexiconModal(token) {
  const lower = token.toLowerCase();
  const idIn = el("input", { type: "text", className: "input mono", value: `lex_${lower}` });
  const lemmaIn = el("input", { type: "text", className: "input", value: token });
  const posSel = el("select", { className: "select" }, POS_OPTIONS.map((p) => el("option", { value: p }, p)));
  const transIn = el("input", { type: "text", className: "input", placeholder: "Český překlad…" });
  const introIn = el("input", { type: "number", className: "input", min: "1", max: "16", value: "1" });
  const surfIn = el("input", { type: "text", className: "input mono", value: lower });

  const form = el(
    "div",
    { className: "stack-sm" },
    el("div", { className: "grid-2" }, el("div", { className: "field" }, el("label", { className: "field-label" }, "ID"), idIn), el("div", { className: "field" }, el("label", { className: "field-label" }, "Lemma"), lemmaIn)),
    el("div", { className: "grid-2" }, el("div", { className: "field" }, el("label", { className: "field-label" }, "Slovní druh"), posSel), el("div", { className: "field" }, el("label", { className: "field-label" }, "Lekce zavedení"), introIn)),
    el("div", { className: "field" }, el("label", { className: "field-label" }, "Český překlad"), transIn),
    el("div", { className: "field" }, el("label", { className: "field-label" }, "Surface forms (čárkou)"), surfIn),
    el(
      "button",
      {
        type: "button",
        className: "btn btn-primary",
        onClick: async () => {
          const entry = {
            id: idIn.value.trim(),
            lemma: lemmaIn.value.trim(),
            partOfSpeech: posSel.value,
            translationCs: transIn.value.trim(),
            introducedInLesson: parseInt(introIn.value, 10) || 1,
            surfaceForms: surfIn.value.split(",").map((s) => s.trim().toLowerCase()).filter(Boolean),
          };
          state.lexicon.entries.push(entry);
          await apiPut("/api/lexicon", state.lexicon);
          state.dirty.lexicon = false;
          refreshLexiconDatalist();
          state.validation = await apiGet("/api/validate");
          updateValidationBadge();
          updateDirtyUi();
          closeModal();
          showToast(`Slovo '${token}' přidáno do lexicon.json.`, "ok");
          render();
        },
      },
      "Uložit do lexikonu a znova zkontrolovat"
    )
  );
  openModal(`Přidat chybějící slovo '${token}' do lexikonu`, form);
}

function renderValidationTab() {
  const v = state.validation || { summary: {}, issues: [] };
  const sum = v.summary || {};

  const stats = el(
    "div",
    { className: "stats-row" },
    el("div", { className: "stat-box" }, el("div", { className: `stat-num ${sum.errors ? "pill-err" : "pill-ok"}` }, String(sum.errors ?? 0)), el("div", { className: "muted" }, "Chyby (blokující)")),
    el("div", { className: "stat-box" }, el("div", { className: "stat-num" }, String(sum.warnings ?? 0)), el("div", { className: "muted" }, "Varování (doporučení)")),
    el("div", { className: "stat-box" }, el("div", { className: "stat-num" }, String(sum.lessonsChecked ?? 0)), el("div", { className: "muted" }, "Zkontrolovaných lekcí")),
    el("div", { className: "stat-box" }, el("div", { className: "stat-num" }, String(sum.totalSteps ?? 0)), el("div", { className: "muted" }, "Celkem kroků")),
    el("div", { className: "stat-box" }, el("div", { className: "stat-num" }, String(sum.lexiconCount ?? 0)), el("div", { className: "muted" }, "Hesel v lexikonu"))
  );

  const sevSel = el(
    "select",
    {
      className: "select",
      style: "max-width: 220px",
      onChange: () => {
        state.valSeverityFilter = sevSel.value;
        render();
      },
    },
    el("option", { value: "all", selected: state.valSeverityFilter === "all" }, "Vše (chyby i varování)"),
    el("option", { value: "error", selected: state.valSeverityFilter === "error" }, "Pouze chyby"),
    el("option", { value: "warning", selected: state.valSeverityFilter === "warning" }, "Pouze varování")
  );

  const controls = el(
    "div",
    { className: "subnav card" },
    sevSel,
    el(
      "button",
      {
        type: "button",
        className: "btn btn-sm btn-primary",
        onClick: async () => {
          state.validation = await apiGet("/api/validate");
          updateValidationBadge();
          render();
          showToast("Validace aktualizována.", "info");
        },
      },
      "Znovu zkontrolovat"
    )
  );

  const filtered = (v.issues || []).filter(
    (i) => state.valSeverityFilter === "all" || i.severity === state.valSeverityFilter
  );

  const list = el("div", { className: "stack-sm" });
  if (filtered.length === 0) {
    list.appendChild(el("div", { className: "card pill-ok" }, "✓ Žádné nálezy pro zvolený filtr."));
  } else {
    filtered.forEach((issue) => {
      list.appendChild(
        el(
          "div",
          { className: "card row-between" },
          el(
            "div",
            { className: "stack-xs" },
            el(
              "div",
              { className: "row-gap" },
              el("span", { className: `pill ${issue.severity === "error" ? "pill-err" : "pill-warn"}` }, issue.severity.toUpperCase()),
              el("span", { className: "mono muted" }, issue.code),
              issue.lessonId ? el("span", { className: "pill pill-primary" }, issue.lessonId) : null,
              issue.stepId ? el("span", { className: "mono" }, issue.stepId) : null
            ),
            el("div", {}, issue.message)
          ),
          el(
            "div",
            { className: "row-gap" },
            issue.missingToken
              ? el("button", { type: "button", className: "btn btn-sm btn-secondary", onClick: () => openQuickLexiconModal(issue.missingToken) }, `+ Do lexikonu (${issue.missingToken})`)
              : null,
            issue.lessonId && issue.stepId
              ? el("button", { type: "button", className: "btn btn-sm btn-outline", onClick: () => jumpToIssue(issue) }, "Přejít na krok →")
              : null
          )
        )
      );
    });
  }

  return el("div", {}, stats, controls, list);
}

// ==========================================
// NAVIGATION & GLOBAL ACTIONS
// ==========================================
function switchTab(tabName) {
  state.tab = tabName;
  document.querySelectorAll("#main-tabs .nav-tab").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.tab === tabName);
  });
  render();
}

function render() {
  root.innerHTML = "";
  if (state.tab === "catalog") root.appendChild(renderCatalogTab());
  else if (state.tab === "lesson") root.appendChild(renderLessonTab());
  else if (state.tab === "lexicon") root.appendChild(renderLexiconTab());
  else if (state.tab === "overrides") root.appendChild(renderOverridesTab());
  else if (state.tab === "validation") root.appendChild(renderValidationTab());
}

document.querySelectorAll("#main-tabs .nav-tab").forEach((btn) => {
  btn.addEventListener("click", () => switchTab(btn.dataset.tab));
});

saveBtn.addEventListener("click", saveAllDirty);
document.getElementById("modal-close").addEventListener("click", closeModal);
document.getElementById("modal-backdrop").addEventListener("click", (e) => {
  if (e.target.id === "modal-backdrop") closeModal();
});

document.getElementById("btn-run-tests").addEventListener("click", async () => {
  if (hasUnsavedChanges()) {
    const ok = confirm("Máš neuložené změny. Chceš je před spuštěním Gradle testů uložit?");
    if (ok) await saveAllDirty();
  }
  const body = el("div", { className: "stack-sm" }, el("div", {}, "Spouštím gradlew testDebugUnitTest… může to trvat několik sekund."));
  openModal("Gradle Unit Testy", body);
  try {
    const res = await apiPost("/api/run-tests", {});
    body.innerHTML = "";
    body.append(
      el("div", { className: `pill ${res.ok ? "pill-ok" : "pill-err"}` }, res.ok ? `✓ BUILD SUCCESSFUL (${res.durationSec} s)` : `✕ SELHALO (kód ${res.exitCode}, ${res.durationSec} s)`),
      el("pre", { className: "console-out" }, res.output || "(prázdný výstup)")
    );
  } catch (err) {
    body.innerHTML = "";
    body.appendChild(el("div", { className: "pill pill-err" }, `Chyba: ${err.message}`));
  }
});

window.addEventListener("keydown", (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "s") {
    e.preventDefault();
    if (hasUnsavedChanges()) saveAllDirty();
  }
});

window.addEventListener("beforeunload", (e) => {
  if (hasUnsavedChanges()) {
    e.preventDefault();
    e.returnValue = "";
  }
});

loadAllData().catch((err) => {
  root.innerHTML = "";
  root.appendChild(el("div", { className: "card pill-err" }, `Nepodařilo se načíst obsah: ${err.message}`));
});
