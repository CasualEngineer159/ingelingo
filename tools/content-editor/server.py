# -*- coding: utf-8 -*-
"""Zero-dependency local HTTP server for the IngeLingo PC Content Editor."""

from __future__ import annotations

import argparse
import json
import mimetypes
import os
import re
import subprocess
import sys
import tempfile
import time
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import unquote, urlparse

EDITOR_DIR = Path(__file__).resolve().parent
if str(EDITOR_DIR) not in sys.path:
    sys.path.insert(0, str(EDITOR_DIR))

from validator import evaluate_answer, validate_all_content  # noqa: E402

DEFAULT_REPO_ROOT = EDITOR_DIR.parent.parent
DEFAULT_CONTENT_DIR = DEFAULT_REPO_ROOT / "app" / "src" / "main" / "assets" / "content"
STATIC_DIR = EDITOR_DIR / "static"

ALLOWED_FILENAME_RE = re.compile(r"^(catalog|lexicon|answer_overrides|lesson_\d{2})\.json$")
LESSON_ID_RE = re.compile(r"^lesson_(\d{2})$")


def _safe_json_path(content_dir: Path, filename: str) -> Path:
    if not ALLOWED_FILENAME_RE.match(filename):
        raise ValueError(f"Disallowed file name: {filename}")
    resolved = (content_dir / filename).resolve()
    if resolved.parent != content_dir.resolve():
        raise ValueError(f"Path traversal blocked: {filename}")
    return resolved


def _read_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"))


def _atomic_write_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    serialized = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
    fd, tmp_name = tempfile.mkstemp(prefix=".tmp_", suffix=".json", dir=str(path.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(serialized)
        os.replace(tmp_name, path)
    except Exception:
        try:
            os.unlink(tmp_name)
        except OSError:
            pass
        raise


def _scaffold_lesson(lesson_id: str, catalog_meta: dict[str, Any] | None) -> dict[str, Any]:
    match = LESSON_ID_RE.match(lesson_id)
    if not match:
        raise ValueError(f"Invalid lesson_id: {lesson_id}")
    num = int(match.group(1))
    code_prefix = f"l{num:02d}"
    level = (catalog_meta or {}).get("level") or ("A1" if num <= 10 else "A2")
    title_de = (catalog_meta or {}).get("titleDe") or f"Lektion {num}"
    title_cs = (catalog_meta or {}).get("titleCs") or f"Lekce {num}"
    sub_titles = (catalog_meta or {}).get("subchapterTitlesDe") or [
        "Wortschatz & Redemittel",
        "Grammatik 1",
        "Grammatik 2",
        "Grammatik 3",
        f"Schlusspunkt L{num}",
    ]
    sub_codes = ["A", "B", "C", "D", "E"]
    grammar_id = f"{code_prefix}_g_overview"

    subchapters = []
    for idx, code in enumerate(sub_codes):
        sub_id = f"{code_prefix}_{code.lower()}"
        is_tent = code == "E"
        xps = (80, 100, 120) if is_tent else (40, 50, 60)
        tiers = [
            (1, "BRONZE", "Bronz" if not is_tent else f"Bronzový stan Lekce {num}"),
            (2, "SILVER", "Stříbro" if not is_tent else f"Stříbrný stan Lekce {num}"),
            (3, "GOLD", "Zlato" if not is_tent else f"Zlatý stan Lekce {num}"),
        ]
        passes = []
        for p_idx, (pnum, tier, label) in enumerate(tiers):
            step_id = f"{sub_id}_{tier[0].lower()}_s01"
            passes.append({
                "passNumber": pnum,
                "tier": tier,
                "titleCs": f"{title_cs} – {label}",
                "difficultyLabelCs": f"{label} · Rozpracováno",
                "xpReward": xps[p_idx],
                "steps": [
                    {
                        "id": step_id,
                        "type": "MULTIPLE_CHOICE",
                        "promptCs": f"Ukázková otázka pro {sub_id} ({label}):",
                        "promptDe": "Guten Tag!",
                        "options": ["Dobrý den!", "Na shledanou!", "Děkuji!", "Prosím!"],
                        "correctOptionIndex": 0,
                        "explanationCs": "Nahraď tuto ukázkovou úlohu ostrým obsahem lekce.",
                        "grammarRefId": grammar_id,
                    }
                ],
            })
        subchapters.append({
            "id": sub_id,
            "code": code,
            "titleDe": sub_titles[idx] if idx < len(sub_titles) else f"Teil {code}",
            "titleCs": "Závěrečný stan" if is_tent else f"Podkapitola {code}",
            "focusCs": (catalog_meta or {}).get("subtitleCs") or title_cs,
            "passes": passes,
        })

    return {
        "id": lesson_id,
        "number": num,
        "level": level,
        "titleDe": title_de,
        "titleCs": title_cs,
        "subchapters": subchapters,
        "maintenancePool": [
            {
                "id": f"{code_prefix}_maint_01",
                "type": "MULTIPLE_CHOICE",
                "promptCs": f"Údržba L{num}: Ukázková otázka:",
                "options": ["Dobrý den!", "Na shledanou!", "Děkuji!", "Prosím!"],
                "correctOptionIndex": 0,
                "explanationCs": "Nahraď ostrým obsahem údržby.",
                "grammarRefId": grammar_id,
            }
        ],
        "testOutExercises": [
            {
                "id": f"{code_prefix}_testout_01",
                "type": "MULTIPLE_CHOICE",
                "promptCs": f"Test-out L{num}: Ukázková otázka:",
                "options": ["Dobrý den!", "Na shledanou!", "Děkuji!", "Prosím!"],
                "correctOptionIndex": 0,
                "explanationCs": "Nahraď ostrým obsahem test-outu.",
                "grammarRefId": grammar_id,
            }
        ],
        "vocabulary": [],
        "grammar": [
            {
                "id": grammar_id,
                "lessonNumber": num,
                "titleCs": f"Přehled gramatiky L{num}",
                "summaryCs": f"Základní přehled pro Lekci {num}.",
                "rulesCs": ["Doplň gramatická pravidla podle učebnice."],
                "tables": [],
                "examples": [],
            }
        ],
    }


class ContentEditorConfig:
    def __init__(self, repo_root: Path, content_dir: Path, static_dir: Path):
        self.repo_root = repo_root.resolve()
        self.content_dir = content_dir.resolve()
        self.static_dir = static_dir.resolve()


def make_handler(config: ContentEditorConfig):
    class EditorRequestHandler(BaseHTTPRequestHandler):
        server_version = "IngeLingoContentEditor/1.0"

        def log_message(self, format: str, *args: Any) -> None:
            # Keep console output clean unless debugging
            pass

        def _send_bytes(self, status: int, content_type: str, data: bytes) -> None:
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(data)

        def _send_json(self, status: int, payload: Any) -> None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self._send_bytes(status, "application/json; charset=utf-8", body)

        def _read_json_body(self) -> Any:
            raw_len = self.headers.get("Content-Length", "0")
            try:
                length = int(raw_len)
            except ValueError:
                raise ValueError("Invalid Content-Length")
            if length < 0 or length > 20 * 1024 * 1024:
                raise ValueError("Payload too large")
            raw = self.rfile.read(length)
            return json.loads(raw.decode("utf-8"))

        def _serve_static(self, rel_path: str) -> None:
            clean_rel = rel_path.lstrip("/") or "index.html"
            target = (config.static_dir / clean_rel).resolve()
            if not str(target).startswith(str(config.static_dir)) or not target.is_file():
                self._send_json(404, {"error": "Not found"})
                return
            mime, _ = mimetypes.guess_type(str(target))
            if target.suffix == ".js":
                mime = "application/javascript; charset=utf-8"
            elif target.suffix == ".css":
                mime = "text/css; charset=utf-8"
            elif target.suffix == ".html":
                mime = "text/html; charset=utf-8"
            self._send_bytes(200, mime or "application/octet-stream", target.read_bytes())

        def do_GET(self) -> None:
            parsed = urlparse(self.path)
            path = unquote(parsed.path)

            if not path.startswith("/api/"):
                self._serve_static(path)
                return

            try:
                if path == "/api/catalog":
                    p = _safe_json_path(config.content_dir, "catalog.json")
                    self._send_json(200, _read_json(p))
                    return
                if path == "/api/lexicon":
                    p = _safe_json_path(config.content_dir, "lexicon.json")
                    self._send_json(200, _read_json(p))
                    return
                if path == "/api/overrides":
                    p = _safe_json_path(config.content_dir, "answer_overrides.json")
                    self._send_json(200, _read_json(p))
                    return
                if path == "/api/lessons":
                    cat_path = _safe_json_path(config.content_dir, "catalog.json")
                    catalog = _read_json(cat_path) if cat_path.is_file() else {"lessons": []}
                    on_disk = {f.stem for f in config.content_dir.glob("lesson_*.json")}
                    items = []
                    for meta in catalog.get("lessons", []):
                        lid = meta.get("id")
                        items.append({
                            **meta,
                            "existsOnDisk": lid in on_disk,
                        })
                    self._send_json(200, {"lessons": items})
                    return
                if path.startswith("/api/lessons/"):
                    lid = path[len("/api/lessons/") :]
                    if not LESSON_ID_RE.match(lid):
                        self._send_json(400, {"error": f"Invalid lesson id: {lid}"})
                        return
                    p = _safe_json_path(config.content_dir, f"{lid}.json")
                    if not p.is_file():
                        self._send_json(404, {"error": f"Lesson file {lid}.json does not exist"})
                        return
                    self._send_json(200, _read_json(p))
                    return
                if path == "/api/validate":
                    self._send_json(200, validate_all_content(config.content_dir))
                    return
                self._send_json(404, {"error": "Unknown API endpoint"})
            except ValueError as exc:
                self._send_json(400, {"error": str(exc)})
            except Exception as exc:
                self._send_json(500, {"error": str(exc)})

        def do_PUT(self) -> None:
            parsed = urlparse(self.path)
            path = unquote(parsed.path)
            try:
                data = self._read_json_body()
                if path == "/api/catalog":
                    p = _safe_json_path(config.content_dir, "catalog.json")
                    _atomic_write_json(p, data)
                    self._send_json(200, {"ok": True})
                    return
                if path == "/api/lexicon":
                    p = _safe_json_path(config.content_dir, "lexicon.json")
                    _atomic_write_json(p, data)
                    self._send_json(200, {"ok": True})
                    return
                if path == "/api/overrides":
                    p = _safe_json_path(config.content_dir, "answer_overrides.json")
                    _atomic_write_json(p, data)
                    self._send_json(200, {"ok": True})
                    return
                if path.startswith("/api/lessons/"):
                    lid = path[len("/api/lessons/") :]
                    if not LESSON_ID_RE.match(lid):
                        self._send_json(400, {"error": f"Invalid lesson id: {lid}"})
                        return
                    p = _safe_json_path(config.content_dir, f"{lid}.json")
                    _atomic_write_json(p, data)
                    self._send_json(200, {"ok": True})
                    return
                self._send_json(404, {"error": "Unknown API endpoint"})
            except ValueError as exc:
                self._send_json(400, {"error": str(exc)})
            except Exception as exc:
                self._send_json(500, {"error": str(exc)})

        def do_POST(self) -> None:
            parsed = urlparse(self.path)
            path = unquote(parsed.path)
            try:
                if path.startswith("/api/lessons/") and path.endswith("/create"):
                    lid = path[len("/api/lessons/") : -len("/create")]
                    if not LESSON_ID_RE.match(lid):
                        self._send_json(400, {"error": f"Invalid lesson id: {lid}"})
                        return
                    body = self._read_json_body() if int(self.headers.get("Content-Length", "0") or 0) > 0 else {}
                    p = _safe_json_path(config.content_dir, f"{lid}.json")
                    if p.is_file():
                        self._send_json(409, {"error": f"{lid}.json already exists"})
                        return
                    cat_path = _safe_json_path(config.content_dir, "catalog.json")
                    catalog = _read_json(cat_path) if cat_path.is_file() else {"lessons": []}
                    meta = next((m for m in catalog.get("lessons", []) if m.get("id") == lid), None)
                    lesson = _scaffold_lesson(lid, meta)
                    _atomic_write_json(p, lesson)
                    if body.get("markAvailable", True) and meta is not None:
                        meta["assetFile"] = f"{lid}.json"
                        meta["available"] = True
                        _atomic_write_json(cat_path, catalog)
                    self._send_json(201, {"ok": True, "lesson": lesson, "catalog": catalog})
                    return

                if path == "/api/evaluate-template":
                    body = self._read_json_body()
                    result = evaluate_answer(
                        user_input=str(body.get("userInput", "")),
                        acceptable_answers=list(body.get("patterns") or []),
                        extra_overrides=list(body.get("extraOverrides") or []),
                        strict_umlauts=bool(body.get("strictUmlauts", False)),
                    )
                    self._send_json(200, result)
                    return

                if path == "/api/run-tests":
                    gradlew = config.repo_root / ("gradlew.bat" if os.name == "nt" else "gradlew")
                    if not gradlew.is_file():
                        self._send_json(404, {"error": f"Gradle wrapper not found at {gradlew}"})
                        return
                    t0 = time.monotonic()
                    cmd = [str(gradlew), "testDebugUnitTest"]
                    proc = subprocess.run(
                        cmd,
                        cwd=str(config.repo_root),
                        capture_output=True,
                        text=True,
                        encoding="utf-8",
                        errors="replace",
                        timeout=180,
                    )
                    dur = round(time.monotonic() - t0, 2)
                    combined = (proc.stdout or "") + ("\n" + proc.stderr if proc.stderr else "")
                    self._send_json(200, {
                        "ok": proc.returncode == 0,
                        "exitCode": proc.returncode,
                        "durationSec": dur,
                        "output": combined.strip(),
                    })
                    return

                self._send_json(404, {"error": "Unknown API endpoint"})
            except ValueError as exc:
                self._send_json(400, {"error": str(exc)})
            except subprocess.TimeoutExpired:
                self._send_json(504, {"error": "Gradle testy překročily časový limit 180 s."})
            except Exception as exc:
                self._send_json(500, {"error": str(exc)})

    return EditorRequestHandler


def create_server(
    host: str = "127.0.0.1",
    port: int = 8765,
    content_dir: Path = DEFAULT_CONTENT_DIR,
    repo_root: Path = DEFAULT_REPO_ROOT,
) -> ThreadingHTTPServer:
    config = ContentEditorConfig(repo_root=repo_root, content_dir=content_dir, static_dir=STATIC_DIR)
    handler = make_handler(config)
    for offset in range(15):
        candidate_port = 0 if port == 0 else port + offset
        try:
            return ThreadingHTTPServer((host, candidate_port), handler)
        except OSError:
            if port == 0 or offset == 14:
                raise
    raise RuntimeError("Could not bind local server port")


def main() -> None:
    parser = argparse.ArgumentParser(description="IngeLingo PC Content Editor Server")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--no-browser", action="store_true")
    args = parser.parse_args()

    srv = create_server(port=args.port)
    actual_port = srv.server_address[1]
    url = f"http://127.0.0.1:{actual_port}/"
    print(f"IngeLingo Content Editor bezi na {url}")
    print(f"Adresar obsahu: {DEFAULT_CONTENT_DIR}")
    print("Pro ukonceni stiskni Ctrl+C.")
    if not args.no_browser:
        webbrowser.open(url)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        print("\nUkoncuji server...")
    finally:
        srv.server_close()


if __name__ == "__main__":
    main()
