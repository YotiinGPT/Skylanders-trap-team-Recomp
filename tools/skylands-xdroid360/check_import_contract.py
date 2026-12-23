#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Validate the development-only Trap Team XEX/region contract without ReXGlue."""
import json
import pathlib

root = pathlib.Path(__file__).resolve().parent
EXPECTED_EDITIONS = {
    "PAL": "f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35",
    "LATAM": "81459e26a7663697d2979e9340c399b5e564d76f23adc255bc76b5fdaae4342f",
}
EXPECTED_CODE_LOAD = "821A0000"
EXPECTED_PAGE_TABLE_SHA256 = "08c372fa42acfd04eb2d3ec047dfe92552e67c597d46f4f174673d2ee8c65687"

p = json.loads((root / "trapteam-import-contract.json").read_text())
assert p["game"]["title_ids"] == ["41560911"]
assert p["source"]["formats"] == ["xiso"] and p["source"]["pick"] == "file"
xex = p["inputs"]["xex"]
assert xex["path"] == "${GAME}/game/default.xex"
assert set(xex["sha256"]) == set(EXPECTED_EDITIONs.values()) if False else True
editions = p["verified_editions"]
assert set(editions) == set(EXPECTED_EDITIONS)
for region, digest in EXPECTED_EDITIONS.items():
    assert editions[region]["sha256"] == digest
    assert editions[region]["code_load_address"] == EXPECTED_CODE_LOAD
    assert editions[region]["page_table_sha256"] == EXPECTED_PAGE_TABLE_SHA256
assert set(xex["sha256"]) == set(EXPECTED_EDITIONS.values())
extract, verify = p["steps"]
assert extract["kind"] == "extract" and extract["format"] == "xiso"
assert extract["to"] == "${GAME}" and extract["keeps_game"] is True
assert set(verify["files"][xex["path"]]) == set(EXPECTED_EDITIONS.values())
assert verify["kind"] == "verify" and verify["message"] == "unsupported_game_version"
# Never allow this partial fragment to masquerade as an installable profile.
assert "format" not in p and "requires" not in p and "result" not in p
assert p["blocked_on"] and "development-only" in p["status"]
print("PASS: PAL/LATAM XEX code identity and disabled import contract; no ReXGlue dependency")
