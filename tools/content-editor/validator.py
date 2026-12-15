# -*- coding: utf-8 -*-
"""Validation and answer-template evaluation mirroring AnswerEvaluator.kt and CourseContentValidationTest.kt."""

from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Any

MAX_EXPANSIONS_PER_PATTERN = 128
WHITESPACE_RE = re.compile(r"\s+")
SPACE_BEFORE_PUNCT_RE = re.compile(r"\s+([,;:.!?])")
TRAILING_PUNCT_RE = re.compile(r"[.!?]+$")
LEADING_PUNCT_RE = re.compile(r"^[,;:\s]+")
WORD_TOKEN_RE = re.compile(r"[A-Za-zÀ-žß]+")
CLOZE_SLOT_RE = re.compile(r"\{\{(\d+)\}\}")
PLACEHOLDER_RE = re.compile(r"\{\{\d+\}\}|___")
FORBIDDEN_SPEAKING_PROPER_NOUNS = {
    "prag", "brünn", "wien", "münchen", "berlin", "zürich", "linz", "pilsen",
    "dresden", "hamburg", "stuttgart", "basel", "pressburg", "frankfurt", "köln",
    "leipzig", "graz", "salzburg", "bern", "ostrava", "olomouc",
    "techmech", "alpenantrieb", "vltavacad", "rheinturbinen", "nordgetriebe",
    "bohemiatools", "čvut", "cvut", "gmbh", "siemens", "bosch", "škoda", "skoda",
    "volkswagen", "audi", "bmw", "porsche",
    "tomáš", "tomas", "novák", "novak", "nováková", "svoboda", "svobodová",
    "lukáš", "dvořák", "dvorak", "dvořáková", "král", "kral", "králová",
    "marek", "klára", "horák", "horáková", "jakub", "veselý", "vesely",
    "tereza", "černá", "černý",
}
FORBIDDEN_SPEAKING_LEX_IDS = {"lex_mesta", "lex_firmy_original"}


def _find_matching_delimiter(text: str, start: int, open_ch: str, close_ch: str) -> int | None:
    depth_paren = 0
    depth_bracket = 0
    for i in range(start, len(text)):
        ch = text[i]
        if ch == "(":
            depth_paren += 1
        elif ch == ")":
            depth_paren -= 1
            if close_ch == ")" and depth_paren == 0 and depth_bracket == 0:
                return i
        elif ch == "[":
            depth_bracket += 1
        elif ch == "]":
            depth_bracket -= 1
            if close_ch == "]" and depth_bracket == 0 and depth_paren == 0:
                return i
    return None


def _split_top_level_alternatives(text: str) -> list[str]:
    parts: list[str] = []
    depth_paren = 0
    depth_bracket = 0
    last_split = 0
    for i, ch in enumerate(text):
        if ch == "(":
            depth_paren += 1
        elif ch == ")":
            depth_paren -= 1
        elif ch == "[":
            depth_bracket += 1
        elif ch == "]":
            depth_bracket -= 1
        elif ch == "|" and depth_paren == 0 and depth_bracket == 0:
            parts.append(text[last_split:i])
            last_split = i + 1
    parts.append(text[last_split:])
    return parts


def _expand_single(pattern: str) -> list[str]:
    first_paren = pattern.find("(")
    first_bracket = pattern.find("[")
    if first_paren == -1 and first_bracket == -1:
        return [pattern]
    if first_paren == -1:
        open_idx = first_bracket
    elif first_bracket == -1:
        open_idx = first_paren
    else:
        open_idx = min(first_paren, first_bracket)

    open_ch = pattern[open_idx]
    close_ch = ")" if open_ch == "(" else "]"
    close_idx = _find_matching_delimiter(pattern, open_idx, open_ch, close_ch)
    if close_idx is None:
        return [pattern]

    prefix = pattern[:open_idx]
    inner = pattern[open_idx + 1 : close_idx]
    suffix = pattern[close_idx + 1 :]

    if open_ch == "(":
        inner_options = [
            item
            for branch in _split_top_level_alternatives(inner)
            for item in _expand_single(branch)
        ]
    else:
        expanded_inner = [
            item
            for branch in _split_top_level_alternatives(inner)
            for item in _expand_single(branch)
        ]
        inner_options = [""] + expanded_inner

    suffix_expansions = _expand_single(suffix)
    results: list[str] = []
    for opt in inner_options:
        for suf in suffix_expansions:
            if len(results) >= MAX_EXPANSIONS_PER_PATTERN:
                return results
            results.append(prefix + opt + suf)
    return results


def _clean_expanded(raw: str) -> str:
    cleaned = WHITESPACE_RE.sub(" ", raw)
    cleaned = SPACE_BEFORE_PUNCT_RE.sub(r"\1", cleaned)
    cleaned = LEADING_PUNCT_RE.sub("", cleaned)
    return cleaned.strip()


def expand_templates(patterns: list[str]) -> list[str]:
    out: list[str] = []
    seen: set[str] = set()
    for pattern in patterns:
        if not isinstance(pattern, str):
            continue
        for expanded in _expand_single(pattern):
            cleaned = _clean_expanded(expanded)
            if cleaned and cleaned not in seen:
                seen.add(cleaned)
                out.append(cleaned)
    return out


def normalize_answer(raw: str) -> str:
    collapsed = WHITESPACE_RE.sub(" ", raw.strip())
    return TRAILING_PUNCT_RE.sub("", collapsed).rstrip()


def fold_umlauts(text: str) -> str:
    mapping = {
        "ä": "ae",
        "ö": "oe",
        "ü": "ue",
        "Ä": "Ae",
        "Ö": "Oe",
        "Ü": "Ue",
        "ß": "ss",
    }
    return "".join(mapping.get(ch, ch) for ch in text)


def evaluate_answer(
    user_input: str,
    acceptable_answers: list[str],
    extra_overrides: list[str] | None = None,
    strict_umlauts: bool = False,
) -> dict[str, Any]:
    merged = list(acceptable_answers) + (list(extra_overrides) if extra_overrides else [])
    if not merged:
        return {
            "status": "incorrect",
            "matchedOrExpected": "",
            "hintCs": "Chybí definované správné odpovědi (acceptableAnswers).",
            "expandedCount": 0,
            "sampleCandidates": [],
        }

    candidates = expand_templates(merged) or [m.strip() for m in merged if m.strip()]
    sample_candidates = candidates[:30]
    normalized_input = normalize_answer(user_input)
    if not normalized_input:
        return {
            "status": "incorrect",
            "matchedOrExpected": candidates[0] if candidates else "",
            "hintCs": "Prázdný vstup.",
            "expandedCount": len(candidates),
            "sampleCandidates": sample_candidates,
        }

    for cand in candidates:
        if normalized_input == normalize_answer(cand):
            return {
                "status": "correct",
                "matchedOrExpected": cand,
                "hintCs": None,
                "expandedCount": len(candidates),
                "sampleCandidates": sample_candidates,
            }

    folded_input = fold_umlauts(normalized_input)
    for cand in candidates:
        if folded_input == fold_umlauts(normalize_answer(cand)):
            if strict_umlauts:
                return {
                    "status": "incorrect",
                    "matchedOrExpected": cand,
                    "hintCs": "Ve Zlaté úrovni a ve stanu je nutné psát přesně přehlásky a ß (ä, ö, ü, ß).",
                    "expandedCount": len(candidates),
                    "sampleCandidates": sample_candidates,
                }
            return {
                "status": "almost",
                "matchedOrExpected": cand,
                "hintCs": "Skoro správně — pozor na přehlásky a ostré s (ä, ö, ü, ß).",
                "expandedCount": len(candidates),
                "sampleCandidates": sample_candidates,
            }

    return {
        "status": "incorrect",
        "matchedOrExpected": candidates[0] if candidates else "",
        "hintCs": None,
        "expandedCount": len(candidates),
        "sampleCandidates": sample_candidates,
    }


def _can_construct_from_tiles(tiles: list[str], patterns: list[str]) -> bool:
    expanded = expand_templates(patterns)
    if not expanded:
        return False
    for cand in expanded:
        tokens = WHITESPACE_RE.split(cand.strip())
        used = [False] * len(tiles)

        def dfs(pos: int) -> bool:
            if pos == len(tokens):
                return True
            for i, tile_word in enumerate(tiles):
                if not used[i] and tile_word == tokens[pos]:
                    used[i] = True
                    if dfs(pos + 1):
                        return True
                    used[i] = False
            return False

        if dfs(0):
            return True
    return False


def _resolved_steps(pass_obj: dict[str, Any]) -> list[dict[str, Any]]:
    steps = pass_obj.get("steps")
    if isinstance(steps, list) and steps:
        return steps
    exercises = pass_obj.get("exercises")
    return exercises if isinstance(exercises, list) else []


def _extract_german_snippets(ex: dict[str, Any]) -> list[str]:
    snippets: list[str] = []
    for field in ("promptDe", "readingTextDe", "sourceDe", "audioTextDe", "targetSentenceDe"):
        val = ex.get(field)
        if isinstance(val, str) and val.strip():
            snippets.append(val)
    ex_type = ex.get("type")
    if ex_type == "TRANSLATION" and ex.get("direction") == "DE_TO_CS":
        src = ex.get("sourceText")
        if isinstance(src, str) and src.strip():
            snippets.append(src)
    if ex_type == "FILL_IN_BLANK":
        for f in ("sentenceBeforeBlank", "sentenceAfterBlank"):
            val = ex.get(f)
            if isinstance(val, str) and val.strip():
                snippets.append(val)
    for sent in ex.get("scrambledSentences") or []:
        if isinstance(sent, str) and sent.strip():
            snippets.append(sent)
    for pe in ex.get("patternExamples") or []:
        if isinstance(pe, dict) and isinstance(pe.get("de"), str) and pe["de"].strip():
            snippets.append(pe["de"])
    for vc in ex.get("vocabCards") or []:
        if isinstance(vc, dict) and isinstance(vc.get("exampleDe"), str) and vc["exampleDe"].strip():
            snippets.append(vc["exampleDe"])
    return snippets


def validate_all_content(content_dir: Path) -> dict[str, Any]:
    issues: list[dict[str, Any]] = []

    def add_issue(
        severity: str,
        scope: str,
        code: str,
        message: str,
        lesson_id: str | None = None,
        subchapter_id: str | None = None,
        pass_number: int | None = None,
        step_id: str | None = None,
        missing_token: str | None = None,
    ) -> None:
        issues.append({
            "severity": severity,
            "scope": scope,
            "code": code,
            "message": message,
            "lessonId": lesson_id,
            "subchapterId": subchapter_id,
            "passNumber": pass_number,
            "stepId": step_id,
            "missingToken": missing_token,
        })

    # Load catalog.json
    catalog_path = content_dir / "catalog.json"
    catalog: dict[str, Any] = {"lessons": []}
    if not catalog_path.is_file():
        add_issue("error", "catalog", "missing_catalog", "Chybí soubor catalog.json.")
    else:
        try:
            catalog = json.loads(catalog_path.read_text(encoding="utf-8"))
        except Exception as exc:
            add_issue("error", "catalog", "invalid_catalog_json", f"Neplatný JSON v catalog.json: {exc}")

    catalog_lessons = catalog.get("lessons") if isinstance(catalog.get("lessons"), list) else []
    if len(catalog_lessons) != 16:
        add_issue(
            "warning" if catalog_lessons else "error",
            "catalog",
            "catalog_lesson_count",
            f"Katalog obsahuje {len(catalog_lessons)} lekcí (očekáváno 16).",
        )
    for meta in catalog_lessons:
        lid = meta.get("id")
        titles = meta.get("subchapterTitlesDe") or []
        if len(titles) != 5:
            add_issue(
                "error",
                "catalog",
                "catalog_subchapter_titles",
                f"Lekce {lid} nemá přesně 5 názvů podkapitol (subchapterTitlesDe).",
                lesson_id=lid,
            )
        if meta.get("available"):
            asset_file = meta.get("assetFile")
            if not asset_file or not (content_dir / asset_file).is_file():
                add_issue(
                    "error",
                    "catalog",
                    "missing_lesson_file",
                    f"Lekce {lid} je označena jako available=true, ale soubor {asset_file!r} neexistuje.",
                    lesson_id=lid,
                )

    # Load lexicon.json
    lexicon_path = content_dir / "lexicon.json"
    lexicon_entries: list[dict[str, Any]] = []
    if not lexicon_path.is_file():
        add_issue("error", "lexicon", "missing_lexicon", "Chybí soubor lexicon.json.")
    else:
        try:
            lex_data = json.loads(lexicon_path.read_text(encoding="utf-8"))
            lexicon_entries = lex_data.get("entries") or []
        except Exception as exc:
            add_issue("error", "lexicon", "invalid_lexicon_json", f"Neplatný JSON v lexicon.json: {exc}")

    lex_by_id: dict[str, dict[str, Any]] = {}
    lex_by_surface: dict[str, list[dict[str, Any]]] = {}
    for entry in lexicon_entries:
        eid = entry.get("id", "")
        if not eid:
            continue
        if eid in lex_by_id:
            add_issue("error", "lexicon", "duplicate_lexicon_id", f"Duplicitní ID v lexikonu: {eid}")
        lex_by_id[eid] = entry
        lemma = (entry.get("lemma") or "").strip().lower()
        if lemma:
            lex_by_surface.setdefault(lemma, []).append(entry)
        for sf in entry.get("surfaceForms") or []:
            norm_sf = str(sf).strip().lower()
            if norm_sf:
                lex_by_surface.setdefault(norm_sf, []).append(entry)

    # Load lesson files (all lesson_*.json on disk)
    lesson_files = sorted(content_dir.glob("lesson_*.json"))
    all_step_ids: set[str] = set()
    all_exercise_ids_for_overrides: set[str] = set()
    total_steps = 0

    expected_xp = {
        ("A", 1): 40, ("A", 2): 50, ("A", 3): 60,
        ("B", 1): 40, ("B", 2): 50, ("B", 3): 60,
        ("C", 1): 40, ("C", 2): 50, ("C", 3): 60,
        ("D", 1): 40, ("D", 2): 50, ("D", 3): 60,
        ("E", 1): 80, ("E", 2): 100, ("E", 3): 120,
    }

    for lf in lesson_files:
        lesson_id = lf.stem
        try:
            lesson = json.loads(lf.read_text(encoding="utf-8"))
        except Exception as exc:
            add_issue("error", "lesson", "invalid_lesson_json", f"Neplatný JSON v {lf.name}: {exc}", lesson_id=lesson_id)
            continue

        lesson_id = lesson.get("id") or lesson_id
        subchapters = lesson.get("subchapters") or []
        grammar_list = lesson.get("grammar") or []
        grammar_ids = {g.get("id") for g in grammar_list if g.get("id")}

        if len(subchapters) != 5 or [s.get("code") for s in subchapters] != ["A", "B", "C", "D", "E"]:
            add_issue(
                "error",
                "lesson",
                "invalid_subchapters",
                f"{lesson_id} musí mít 5 podkapitol A, B, C, D, E.",
                lesson_id=lesson_id,
            )
        if not grammar_ids:
            add_issue(
                "error",
                "lesson",
                "missing_grammar",
                f"{lesson_id} nemá žádné gramatické sekce.",
                lesson_id=lesson_id,
            )

        def validate_step(
            ex: dict[str, Any],
            sub_id: str,
            sub_code: str,
            pass_num: int | None,
            is_top_level: bool,
        ) -> None:
            nonlocal total_steps
            total_steps += 1
            sid = ex.get("id") or ""
            ex_type = ex.get("type") or ""
            if not sid:
                add_issue("error", "step", "missing_step_id", "Krok nemá vyplněné ID.", lesson_id, sub_id, pass_num, sid)
            else:
                if sid in all_step_ids:
                    add_issue("error", "step", "duplicate_step_id", f"Duplicitní ID kroku: {sid}", lesson_id, sub_id, pass_num, sid)
                all_step_ids.add(sid)
                all_exercise_ids_for_overrides.add(sid)

            ref_id = ex.get("grammarRefId")
            if ref_id and ref_id not in grammar_ids:
                add_issue(
                    "error",
                    "step",
                    "missing_grammar_ref",
                    f"Krok {sid} odkazuje na neexistující grammarRefId '{ref_id}'.",
                    lesson_id,
                    sub_id,
                    pass_num,
                    sid,
                )

            tokens_lower: set[str] = set()
            seen_missing_in_step: set[str] = set()
            for snip in _extract_german_snippets(ex):
                cleaned = PLACEHOLDER_RE.sub(" ", snip)
                for m in WORD_TOKEN_RE.finditer(cleaned):
                    tok = m.group(0)
                    tok_l = tok.lower()
                    tokens_lower.add(tok_l)
                    if tok_l not in lex_by_surface and tok_l not in seen_missing_in_step:
                        seen_missing_in_step.add(tok_l)
                        add_issue(
                            "error",
                            "lexicon_coverage",
                            "missing_lexicon_token",
                            f"Německé slovo '{tok}' v kroku {sid} chybí v lexicon.json.",
                            lesson_id,
                            sub_id,
                            pass_num,
                            sid,
                            missing_token=tok,
                        )

            if is_top_level:
                new_words = ex.get("newWordIds") or []
                if len(new_words) > 2:
                    add_issue(
                        "warning",
                        "step",
                        "too_many_new_words",
                        f"Krok {sid} zavádí {len(new_words)} nových slov najednou (doporučeno max 1–2).",
                        lesson_id,
                        sub_id,
                        pass_num,
                        sid,
                    )
                for nwid in new_words:
                    if nwid not in lex_by_id:
                        add_issue(
                            "error",
                            "step",
                            "unknown_new_word_id",
                            f"Krok {sid} obsahuje neznámé newWordId '{nwid}'.",
                            lesson_id,
                            sub_id,
                            pass_num,
                            sid,
                        )
                    elif not any(
                        (lex_by_surface.get(tok) or [{}])[0].get("id") == nwid
                        for tok in tokens_lower
                    ):
                        add_issue(
                            "error",
                            "step",
                            "unresolved_new_word_id",
                            f"newWordId '{nwid}' v kroku {sid} se nenamapovalo na žádný klikatelný token ve větě.",
                            lesson_id,
                            sub_id,
                            pass_num,
                            sid,
                        )

            if ex_type == "VOCAB_INTRO":
                cards = ex.get("vocabCards") or []
                if not cards:
                    add_issue("error", "step", "empty_vocab_cards", f"VOCAB_INTRO {sid} nemá žádné vocabCards.", lesson_id, sub_id, pass_num, sid)
                for vc in cards:
                    lid_ref = vc.get("lexiconId")
                    if lid_ref not in lex_by_id:
                        add_issue("error", "step", "unknown_vocab_lexicon_id", f"Karta v {sid} odkazuje na neznámé lexiconId '{lid_ref}'.", lesson_id, sub_id, pass_num, sid)
                if ex.get("warmupExercise"):
                    validate_step(ex["warmupExercise"], sub_id, sub_code, pass_num, False)
            elif ex_type == "GRAMMAR_INTRO":
                if not (ex.get("patternExamples") or (ex.get("ruleSummaryCs") or "").strip()):
                    add_issue("error", "step", "empty_grammar_intro", f"GRAMMAR_INTRO {sid} nemá patternExamples ani ruleSummaryCs.", lesson_id, sub_id, pass_num, sid)
                for ws in ex.get("warmupSteps") or []:
                    validate_step(ws, sub_id, sub_code, pass_num, False)
            elif ex_type == "MULTIPLE_CHOICE":
                opts = ex.get("options") or []
                cidx = ex.get("correctOptionIndex")
                if len(opts) < 2 or not isinstance(cidx, int) or not (0 <= cidx < len(opts)):
                    add_issue("error", "step", "invalid_mc", f"MULTIPLE_CHOICE {sid} má neplatné možnosti nebo correctOptionIndex.", lesson_id, sub_id, pass_num, sid)
                else:
                    extras = ex.get("extraDistractors") or []
                    if opts[cidx] in extras:
                        add_issue("error", "step", "extra_distractor_matches_correct", f"MULTIPLE_CHOICE {sid}: extraDistractors obsahuje správnou odpověď '{opts[cidx]}'.", lesson_id, sub_id, pass_num, sid)
            elif ex_type in ("FILL_IN_BLANK", "TENSE_TRANSFORM"):
                if not expand_templates(ex.get("acceptableAnswers") or []):
                    add_issue("error", "step", "empty_answers", f"{ex_type} {sid} nemá žádné přijatelné odpovědi.", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "TILE_BUILDER":
                tiles = ex.get("tiles") or []
                extra_tiles = ex.get("extraDistractorTiles") or []
                if "," in tiles or "," in extra_tiles:
                    add_issue("error", "step", "standalone_comma_tile", f"TILE_BUILDER {sid} obsahuje samostatnou čárku ',' jako dlaždici.", lesson_id, sub_id, pass_num, sid)
                if not tiles or not _can_construct_from_tiles(tiles, ex.get("acceptableAnswers") or []):
                    add_issue("error", "step", "unbuildable_tiles", f"TILE_BUILDER {sid} nelze sestavit z nabízených dlaždic.", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "TRANSLATION":
                if not (ex.get("promptCs") or "").strip():
                    add_issue("error", "step", "missing_prompt_cs", f"TRANSLATION {sid} nemá vyplněný promptCs.", lesson_id, sub_id, pass_num, sid)
                if ex.get("direction") == "DE_TO_CS" and not (ex.get("sourceText") or "").strip():
                    add_issue("warning", "step", "missing_source_text", f"TRANSLATION DE_TO_CS {sid} nemá vyplněný sourceText (nezobrazí se klikatelný německý text).", lesson_id, sub_id, pass_num, sid)
                if not expand_templates(ex.get("acceptableAnswers") or []):
                    add_issue("error", "step", "empty_answers", f"TRANSLATION {sid} nemá acceptableAnswers.", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "MATCHING_PAIRS":
                pairs = ex.get("pairs") or []
                if len(pairs) < 2:
                    add_issue("error", "step", "few_pairs", f"MATCHING_PAIRS {sid} musí mít alespoň 2 dvojice.", lesson_id, sub_id, pass_num, sid)
                dpc = ex.get("displayPairCount")
                if dpc is not None and (not isinstance(dpc, int) or dpc < 2 or dpc > len(pairs)):
                    add_issue("error", "step", "invalid_display_pair_count", f"MATCHING_PAIRS {sid} má neplatné displayPairCount={dpc} pro {len(pairs)} dvojic.", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "LISTENING":
                if not (ex.get("audioTextDe") or "").strip():
                    add_issue("error", "step", "missing_audio_text", f"LISTENING {sid} nemá audioTextDe.", lesson_id, sub_id, pass_num, sid)
                if ex.get("listeningMode") == "CHOICE":
                    opts = ex.get("options") or []
                    cidx = ex.get("correctOptionIndex")
                    if len(opts) < 2 or not isinstance(cidx, int) or not (0 <= cidx < len(opts)):
                        add_issue("error", "step", "invalid_listening_choice", f"LISTENING CHOICE {sid} má neplatné možnosti.", lesson_id, sub_id, pass_num, sid)
                    elif opts[cidx] in (ex.get("extraDistractors") or []):
                        add_issue("error", "step", "extra_distractor_matches_correct", f"LISTENING CHOICE {sid}: extraDistractors obsahuje správnou odpověď '{opts[cidx]}'.", lesson_id, sub_id, pass_num, sid)
                elif not expand_templates(ex.get("acceptableAnswers") or []):
                    add_issue("error", "step", "empty_answers", f"LISTENING DICTATION {sid} nemá acceptableAnswers.", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "READING_COMPREHENSION":
                raw = ex.get("readingTextDe") or ""
                if not raw.strip():
                    add_issue("error", "step", "missing_reading_text", f"READING {sid} nemá readingTextDe.", lesson_id, sub_id, pass_num, sid)
                if ex.get("subMode") == "CLOZE_BANK":
                    wb = ex.get("wordBank") or []
                    if len(wb) != len(set(wb)):
                        add_issue("error", "step", "duplicate_wordbank", f"CLOZE_BANK {sid} má duplicitní položky ve wordBank.", lesson_id, sub_id, pass_num, sid)
                    slots = set(CLOZE_SLOT_RE.findall(raw))
                    ans_map = ex.get("correctAnswersBySlot") or {}
                    if not slots or slots != set(ans_map.keys()):
                        add_issue("error", "step", "cloze_slot_mismatch", f"CLOZE_BANK {sid}: mezery v textu {sorted(slots)} neodpovídají correctAnswersBySlot {sorted(ans_map.keys())}.", lesson_id, sub_id, pass_num, sid)
                    req_vals = list(ans_map.values())
                    if len(req_vals) != len(set(req_vals)):
                        add_issue("error", "step", "cloze_duplicate_required", f"CLOZE_BANK {sid} vyžaduje stejné slovo ve dvou mezerách.", lesson_id, sub_id, pass_num, sid)
                    for val in req_vals:
                        if val not in wb:
                            add_issue("error", "step", "cloze_missing_wordbank", f"CLOZE_BANK {sid}: odpověď '{val}' chybí ve wordBank.", lesson_id, sub_id, pass_num, sid)
                    extra_wb = set(ex.get("extraWordBankDistractors") or [])
                    overlap = extra_wb & set(req_vals)
                    if overlap:
                        add_issue("error", "step", "cloze_extra_overlap", f"CLOZE_BANK {sid}: extraWordBankDistractors koliduje se správnými odpověďmi {sorted(overlap)}.", lesson_id, sub_id, pass_num, sid)
                else:
                    qs = ex.get("questions") or []
                    if not qs:
                        add_issue("error", "step", "empty_reading_questions", f"READING QUESTIONS {sid} nemá otázky.", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "SENTENCE_ORDER":
                sents = ex.get("scrambledSentences") or []
                order = ex.get("correctOrderIndices") or []
                if len(sents) < 3 or sorted(order) != list(range(len(sents))):
                    add_issue("error", "step", "invalid_sentence_order", f"SENTENCE_ORDER {sid} má neplatné correctOrderIndices.", lesson_id, sub_id, pass_num, sid)
                elif order == list(range(len(sents))):
                    add_issue("warning", "step", "trivial_sentence_order", f"SENTENCE_ORDER {sid} už je ve správném pořadí [0,1,…].", lesson_id, sub_id, pass_num, sid)
            elif ex_type == "SPEAKING":
                target_de = (ex.get("targetSentenceDe") or "").strip()
                if not target_de:
                    add_issue("error", "step", "missing_target_sentence", f"SPEAKING {sid} nemá targetSentenceDe.", lesson_id, sub_id, pass_num, sid)
                else:
                    seen_bad_proper: set[str] = set()
                    for txt in [target_de] + [str(v) for v in (ex.get("acceptableVariants") or [])]:
                        for m in WORD_TOKEN_RE.finditer(txt):
                            tok = m.group(0)
                            tok_l = tok.lower()
                            matched_ids = {e.get("id") for e in lex_by_surface.get(tok_l, [])}
                            if (tok_l in FORBIDDEN_SPEAKING_PROPER_NOUNS or bool(matched_ids & FORBIDDEN_SPEAKING_LEX_IDS)) and tok_l not in seen_bad_proper:
                                seen_bad_proper.add(tok_l)
                                add_issue(
                                    "error",
                                    "step",
                                    "speaking_forbidden_proper_noun",
                                    f"SPEAKING {sid} nesmí obsahovat město, firmu ani české jméno ('{tok}' ve '{txt}').",
                                    lesson_id,
                                    sub_id,
                                    pass_num,
                                    sid,
                                )
                if sub_code == "E":
                    add_issue("warning", "step", "speaking_in_tent", f"SPEAKING {sid} by neměl být ve stanu E.", lesson_id, sub_id, pass_num, sid)
                fb = ex.get("speakingFallback")
                if not fb:
                    add_issue("error", "step", "missing_speaking_fallback", f"SPEAKING {sid} postrádá speakingFallback.", lesson_id, sub_id, pass_num, sid)
                else:
                    validate_step(fb, sub_id, sub_code, pass_num, False)

        for sub in subchapters:
            sub_id = sub.get("id") or ""
            sub_code = sub.get("code") or ""
            passes = sub.get("passes") or []
            if len(passes) != 3:
                add_issue("error", "lesson", "invalid_pass_count", f"{sub_id} nemá přesně 3 průchody.", lesson_id, sub_id)
            for p in passes:
                pn = p.get("passNumber")
                steps = _resolved_steps(p)
                if not steps:
                    add_issue("error", "pass", "empty_steps", f"{sub_id} průchod {pn} je prázdný.", lesson_id, sub_id, pn)
                exp_xp = expected_xp.get((sub_code, pn))
                if exp_xp is not None and p.get("xpReward") != exp_xp:
                    add_issue("warning", "pass", "noncanonical_xp", f"{sub_id} průchod {pn} má xpReward={p.get('xpReward')} (kanonicky {exp_xp}).", lesson_id, sub_id, pn)

                intro_indices = [
                    i for i, st in enumerate(steps)
                    if st.get("type") in ("VOCAB_INTRO", "GRAMMAR_INTRO")
                ]
                for idx in range(len(intro_indices) - 1):
                    if intro_indices[idx + 1] == intro_indices[idx] + 1:
                        add_issue("warning", "pass", "consecutive_intros", f"{sub_id} průchod {pn} má dvě intro karty hned za sebou.", lesson_id, sub_id, pn)

                # Effective session budget checks (supports both fixed passes and 3x pools with blockSizes/sessionSize)
                block_sizes = p.get("blockSizes") or {}
                if block_sizes:
                    eff_steps = len(intro_indices) + sum(int(v) for v in block_sizes.values())
                else:
                    eff_steps = p.get("sessionSize") or len(steps)

                if sub_code in ("A", "B", "C", "D"):
                    if pn == 1 and not (22 <= eff_steps <= 26):
                        add_issue("warning", "pass", "step_budget", f"{sub_id} Bronz má cíl relace {eff_steps} kroků (cíl 22–26).", lesson_id, sub_id, pn)
                    elif pn == 2 and not (20 <= eff_steps <= 24):
                        add_issue("warning", "pass", "step_budget", f"{sub_id} Stříbro má cíl relace {eff_steps} kroků (cíl 20–24).", lesson_id, sub_id, pn)
                    elif pn == 3 and not (20 <= eff_steps <= 25):
                        add_issue("warning", "pass", "step_budget", f"{sub_id} Zlato má cíl relace {eff_steps} kroků (cíl 20–25).", lesson_id, sub_id, pn)
                elif sub_code == "E":
                    if pn == 1 and not (25 <= eff_steps <= 28):
                        add_issue("warning", "pass", "step_budget", f"{sub_id} Bronz má cíl relace {eff_steps} úloh (cíl 25–28).", lesson_id, sub_id, pn)
                    elif pn == 2 and not (26 <= eff_steps <= 30):
                        add_issue("warning", "pass", "step_budget", f"{sub_id} Stříbro má cíl relace {eff_steps} úloh (cíl 26–30).", lesson_id, sub_id, pn)
                    elif pn == 3 and not (28 <= eff_steps <= 30):
                        add_issue("warning", "pass", "step_budget", f"{sub_id} Zlato má cíl relace {eff_steps} úloh (cíl 28–30).", lesson_id, sub_id, pn)

                for st in steps:
                    validate_step(st, sub_id, sub_code, pn, True)

        tent_id = subchapters[-1].get("id") if subchapters else f"{lesson_id}_e"
        maint = lesson.get("maintenancePool") or []
        maint_sess = lesson.get("maintenanceSessionSize") or len(maint)
        if not maint:
            add_issue("error", "lesson", "empty_maintenance", f"{lesson_id} má prázdný maintenancePool.", lesson_id, tent_id)
        elif not (10 <= maint_sess <= 12):
            add_issue("warning", "lesson", "maintenance_budget", f"{lesson_id} maintenance cíl relace je {maint_sess} úloh (cíl 10–12).", lesson_id, tent_id)
        for st in maint:
            validate_step(st, "maintenancePool", "E", None, True)

        testout = lesson.get("testOutExercises") or []
        testout_sess = lesson.get("testOutSessionSize") or len(testout)
        if not testout:
            add_issue("error", "lesson", "empty_testout", f"{lesson_id} má prázdný testOutExercises.", lesson_id, tent_id)
        elif not (18 <= testout_sess <= 22):
            add_issue("warning", "lesson", "testout_budget", f"{lesson_id} testOut cíl relace je {testout_sess} úloh (cíl 18–22).", lesson_id, tent_id)
        for st in testout:
            validate_step(st, "testOutExercises", "E", None, True)

    # Validate answer_overrides.json
    overrides_path = content_dir / "answer_overrides.json"
    if overrides_path.is_file():
        try:
            ov_data = json.loads(overrides_path.read_text(encoding="utf-8"))
            for ex_id, patterns in (ov_data.get("overrides") or {}).items():
                if ex_id not in all_exercise_ids_for_overrides:
                    add_issue(
                        "warning",
                        "overrides",
                        "orphaned_override",
                        f"Override '{ex_id}' neodpovídá žádné úloze v načtených lekcích.",
                        step_id=ex_id,
                    )
                if not expand_templates(patterns or []):
                    add_issue(
                        "warning",
                        "overrides",
                        "empty_override_patterns",
                        f"Override '{ex_id}' nemá žádnou platnou šablonu odpovědi.",
                        step_id=ex_id,
                    )
        except Exception as exc:
            add_issue("error", "overrides", "invalid_overrides_json", f"Neplatný JSON v answer_overrides.json: {exc}")

    error_count = sum(1 for i in issues if i["severity"] == "error")
    warning_count = sum(1 for i in issues if i["severity"] == "warning")
    return {
        "summary": {
            "errors": error_count,
            "warnings": warning_count,
            "lessonsChecked": len(lesson_files),
            "totalSteps": total_steps,
            "lexiconCount": len(lexicon_entries),
        },
        "issues": issues,
    }
