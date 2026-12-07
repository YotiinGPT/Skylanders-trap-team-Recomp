import inspect
import pathlib
import sys
import tempfile
import unittest
import zipfile
from unittest.mock import patch

import probe

class GateTests(unittest.TestCase):
    def test_unknown_and_wrong_architecture(self):
        for data in [b"", b"\x7fELF\x02\x01"+bytes(100), b"\x7fELF\x01\x02"+bytes(100)]:
            with self.assertRaises(ValueError): probe.identify(data)
    def test_identity_accepts_exact_test_profile_only(self):
        import hashlib, struct
        data=bytearray(64)
        data[:6]=b"\x7fELF\x01\x02"
        struct.pack_into(">H",data,18,20)
        struct.pack_into(">I",data,24,0x2000000)
        fixture={"sha256":hashlib.sha256(data).hexdigest(),"size":64,"entry":0x2000000,"version":16}
        with patch.dict(probe.PROFILE,{"versions":[fixture]}):
            self.assertEqual(probe.identify(data),fixture)
            data[-1]=1
            with self.assertRaises(ValueError):probe.identify(data)
    def test_zip_requires_unique_rpx(self):
        with tempfile.TemporaryDirectory() as td:
            p=pathlib.Path(td)/"test.zip"
            with zipfile.ZipFile(p,"w") as z:z.writestr("code/tfbGame_cafe.rpx",b"sample")
            self.assertEqual(probe.read_input(p),b"sample")
            with zipfile.ZipFile(p,"a") as z:z.writestr("other/tfbGame_cafe.rpx",b"other")
            with self.assertRaises(ValueError):probe.read_input(p)
    def test_hook_opt_out_is_explicit(self):
        sys.path.insert(0,str(probe.ROOT/"tools/recomp"))
        from recomp import Recompiler
        self.assertIn("use_game_hooks",inspect.signature(Recompiler).parameters)

if __name__ == "__main__":unittest.main()
