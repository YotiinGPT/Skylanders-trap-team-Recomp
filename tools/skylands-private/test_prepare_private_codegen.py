# SPDX-License-Identifier: MIT
import hashlib
from pathlib import Path
import tempfile
import unittest

from prepare_private_codegen import copy_verified_xex, validate_workspace, SUPPORTED_XEX_HASHES, PAL_SHA, LATAM_SHA
from unittest.mock import patch

class PrivatePreparationTests(unittest.TestCase):
    def test_verified_copy(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            data = b"XEX2" + bytes(range(64))
            source, target = root / "input", root / "default.xex"
            source.write_bytes(data)
            copy_verified_xex(source, target, hashlib.sha256(data).hexdigest())
            self.assertEqual(target.read_bytes(), data)
            self.assertFalse(target.with_suffix(".xex.part").exists())

    def test_default_allowlist_accepts_both_synthetic_editions(self):
        self.assertEqual(SUPPORTED_XEX_HASHES, {PAL_SHA, LATAM_SHA})
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            inputs = [b"XEX2pal", b"XEX2latam"]
            hashes = {hashlib.sha256(data).hexdigest() for data in inputs}
            with patch("prepare_private_codegen.SUPPORTED_XEX_HASHES", hashes):
                for i, data in enumerate(inputs):
                    src, dst = root / f"input{i}", root / f"output{i}.xex"
                    src.write_bytes(data)
                    copy_verified_xex(src, dst)
                    self.assertEqual(dst.read_bytes(), data)

    def test_wrong_hash_and_magic(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source, target = root / "input", root / "default.xex"
            for data in (b"XEX2wrong", b"BAD!"):
                source.write_bytes(data)
                with self.assertRaises(ValueError):
                    copy_verified_xex(source, target)
                self.assertFalse(target.exists())
                self.assertFalse(target.with_suffix(".xex.part").exists())

    def test_no_overwrite(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            data = b"XEX2test"
            source, target = root / "input", root / "default.xex"
            source.write_bytes(data)
            target.write_bytes(b"existing")
            with self.assertRaises(FileExistsError):
                copy_verified_xex(source, target, hashlib.sha256(data).hexdigest())
            self.assertEqual(target.read_bytes(), b"existing")

    def test_workspace_outside_git(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.assertEqual(validate_workspace(root / "new"), root / "new")
            with self.assertRaises(ValueError):
                validate_workspace(root)
            (root / ".git").mkdir()
            with self.assertRaises(ValueError):
                validate_workspace(root / "new")

if __name__ == "__main__":
    unittest.main()
