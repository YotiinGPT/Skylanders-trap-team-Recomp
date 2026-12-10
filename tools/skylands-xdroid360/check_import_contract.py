#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Validate the import fragment against the previous project's verified XEX allowlist."""
import json
import pathlib
import sys
root = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(root.parent / "skylands-private"))
from prepare_private_codegen import SUPPORTED_XEX_HASHES
p = json.loads((root / "trapteam-import-contract.json").read_text())
assert p["game"]["title_ids"] == ["41560911"]
assert p["source"]["formats"] == ["xiso"] and p["source"]["pick"] == "file"
xex = p["inputs"]["xex"]
assert xex["path"] == "${GAME}/game/default.xex"
assert set(xex["sha256"]) == SUPPORTED_XEX_HASHES
extract, verify = p["steps"]
assert extract["kind"] == "extract" and extract["format"] == "xiso"
assert extract["to"] == "${GAME}" and extract["keeps_game"] is True
assert set(verify["files"][xex["path"]]) == SUPPORTED_XEX_HASHES
assert verify["kind"] == "verify" and verify["message"] == "unsupported_game_version"
# Never allow this partial fragment to masquerade as an installable profile.
assert "format" not in p and "requires" not in p and "result" not in p
assert p["blocked_on"] and "development-only" in p["status"]
print("PASS: Trap Team import contract and existing XEX allowlist; publication disabled")
