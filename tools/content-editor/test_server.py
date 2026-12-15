# -*- coding: utf-8 -*-
"""Unit and HTTP API tests for IngeLingo PC Content Editor."""

from __future__ import annotations

import json
import shutil
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from pathlib import Path

EDITOR_DIR = Path(__file__).resolve().parent
if str(EDITOR_DIR) not in sys.path:
    sys.path.insert(0, str(EDITOR_DIR))

from server import DEFAULT_CONTENT_DIR, DEFAULT_REPO_ROOT, create_server  # noqa: E402
from validator import evaluate_answer, expand_templates, validate_all_content  # noqa: E402


class ContentEditorValidatorTests(unittest.TestCase):
    def test_expand_and_evaluate_parity_with_kotlin(self) -> None:
        patterns = ["[(Dobrý den|Ahoj),] (jmenuji se|moje jméno je) Lukas"]
        expanded = expand_templates(patterns)
        self.assertIn("jmenuji se Lukas", expanded)
        self.assertIn("Dobrý den, moje jméno je Lukas", expanded)
        self.assertIn("Ahoj, jmenuji se Lukas", expanded)

        res_ok = evaluate_answer("  Ich komme   aus Tschechien! ", ["Ich komme aus Tschechien."])
        self.assertEqual("correct", res_ok["status"])

        res_wrong_case = evaluate_answer("mein familienname ist Horák", ["Mein Familienname ist Horák"])
        self.assertEqual("incorrect", res_wrong_case["status"])

        res_almost = evaluate_answer("heisse", ["heiße"], strict_umlauts=False)
        self.assertEqual("almost", res_almost["status"])

        res_strict = evaluate_answer("heisse", ["heiße"], strict_umlauts=True)
        self.assertEqual("incorrect", res_strict["status"])

    def test_real_content_has_zero_errors(self) -> None:
        report = validate_all_content(DEFAULT_CONTENT_DIR)
        self.assertEqual(
            0,
            report["summary"]["errors"],
            f"Unexpected validation errors: {[i for i in report['issues'] if i['severity'] == 'error']}",
        )
        self.assertGreaterEqual(report["summary"]["lessonsChecked"], 2)
        l1_budget_warnings = [
            i
            for i in report["issues"]
            if i.get("lessonId") == "lesson_01"
            and i.get("code") in ("step_budget", "maintenance_budget", "testout_budget")
        ]
        self.assertEqual([], l1_budget_warnings)

    def test_validates_internal_pool_constraints(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            tmp_content = Path(td) / "content"
            shutil.copytree(DEFAULT_CONTENT_DIR, tmp_content)
            l1_path = tmp_content / "lesson_01.json"
            l1 = json.loads(l1_path.read_text(encoding="utf-8"))
            # Inject bad displayPairCount, bad extraDistractorTiles comma, and overlapping extraWordBankDistractors
            bad_mc = next(s for s in l1["subchapters"][0]["passes"][0]["steps"] if s["type"] == "MULTIPLE_CHOICE")
            bad_mc["extraDistractors"] = [bad_mc["options"][bad_mc["correctOptionIndex"]]]
            bad_mp = next(s for s in l1["subchapters"][0]["passes"][0]["steps"] if s["type"] == "MATCHING_PAIRS")
            bad_mp["displayPairCount"] = 99
            bad_tile = next(s for s in l1["subchapters"][0]["passes"][0]["steps"] if s["type"] == "TILE_BUILDER")
            bad_tile["extraDistractorTiles"] = [","]
            bad_cloze = next(
                s
                for s in l1["subchapters"][0]["passes"][2]["steps"]
                if s["type"] == "READING_COMPREHENSION" and s.get("subMode") == "CLOZE_BANK"
            )
            bad_cloze["extraWordBankDistractors"] = [next(iter(bad_cloze["correctAnswersBySlot"].values()))]
            bad_speaking = next(
                s
                for s in l1["subchapters"][0]["passes"][0]["steps"]
                if s["type"] == "SPEAKING"
            )
            bad_speaking["targetSentenceDe"] = "Ich arbeite bei TechMech in Prag."
            l1_path.write_text(json.dumps(l1, ensure_ascii=False), encoding="utf-8")

            report = validate_all_content(tmp_content)
            codes = {i["code"] for i in report["issues"]}
            self.assertIn("extra_distractor_matches_correct", codes)
            self.assertIn("invalid_display_pair_count", codes)
            self.assertIn("standalone_comma_tile", codes)
            self.assertIn("cloze_extra_overlap", codes)
            self.assertIn("speaking_forbidden_proper_noun", codes)


class ContentEditorHttpApiTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.tmp_content = Path(self.tmp_dir.name) / "content"
        shutil.copytree(DEFAULT_CONTENT_DIR, self.tmp_content)
        self.server = create_server(
            host="127.0.0.1",
            port=0,
            content_dir=self.tmp_content,
            repo_root=DEFAULT_REPO_ROOT,
        )
        self.port = self.server.server_address[1]
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self.tmp_dir.cleanup()

    def _request(self, method: str, path: str, body: dict | None = None) -> tuple[int, dict | str]:
        url = f"http://127.0.0.1:{self.port}{path}"
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json; charset=utf-8"} if body is not None else {}
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=10) as resp:
                raw = resp.read().decode("utf-8")
                if resp.headers.get("Content-Type", "").startswith("application/json"):
                    return resp.status, json.loads(raw)
                return resp.status, raw
        except urllib.error.HTTPError as err:
            raw = err.read().decode("utf-8")
            try:
                return err.code, json.loads(raw)
            except Exception:
                return err.code, raw

    def test_serves_static_and_content_endpoints(self) -> None:
        st_html, html = self._request("GET", "/")
        self.assertEqual(200, st_html)
        self.assertIn("IngeLingo", html)

        st_cat, cat = self._request("GET", "/api/catalog")
        self.assertEqual(200, st_cat)
        self.assertEqual(16, len(cat["lessons"]))

        st_l1, l1 = self._request("GET", "/api/lessons/lesson_01")
        self.assertEqual(200, st_l1)
        self.assertEqual("lesson_01", l1["id"])

        st_val, val = self._request("GET", "/api/validate")
        self.assertEqual(200, st_val)
        self.assertEqual(0, val["summary"]["errors"])

        st_ev, ev = self._request(
            "POST",
            "/api/evaluate-template",
            {
                "patterns": ["Ich arbeite in (Prag|Brünn)"],
                "extraOverrides": ["Ich arbeite in Wien"],
                "userInput": "Ich arbeite in Wien!",
                "strictUmlauts": True,
            },
        )
        self.assertEqual(200, st_ev)
        self.assertEqual("correct", ev["status"])

    def test_blocks_invalid_lesson_ids_and_scaffolds_new_lesson(self) -> None:
        st_bad, _ = self._request("GET", "/api/lessons/..%2F..%2Fsecrets")
        self.assertEqual(400, st_bad)

        st_create, created = self._request("POST", "/api/lessons/lesson_03/create", {"markAvailable": True})
        self.assertEqual(201, st_create)
        self.assertTrue(created["ok"])
        self.assertTrue((self.tmp_content / "lesson_03.json").is_file())

        st_get, l3 = self._request("GET", "/api/lessons/lesson_03")
        self.assertEqual(200, st_get)
        l3["titleCs"] = "Upravená Lekce 3"
        st_put, _ = self._request("PUT", "/api/lessons/lesson_03", l3)
        self.assertEqual(200, st_put)

        _, l3_reloaded = self._request("GET", "/api/lessons/lesson_03")
        self.assertEqual("Upravená Lekce 3", l3_reloaded["titleCs"])


if __name__ == "__main__":
    unittest.main()
