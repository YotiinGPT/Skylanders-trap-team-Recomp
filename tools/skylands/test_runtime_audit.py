import tempfile
import unittest
from pathlib import Path
from runtime_audit import scan

class RuntimeAuditTest(unittest.TestCase):
    def test_exact_registration(self):
        wanted={("f","coreinit","OSInitMutex"),("d","coreinit","OSInitMutex"),("f","gx2","GX2Init"),("f","nsyshid","HIDRead")}
        with tempfile.TemporaryDirectory() as td:
            r=Path(td)
            p=r/"runtime/src/hle"
            p.mkdir(parents=True)
            (p/"test.cpp").write_text('HLE(coreinit, OSInitMutex) {}\n// HLE(gx2, GX2Init) {}\nCAFE_EXPORT(other, GX2Init, foo);\nosLib_addFunction("nsyshid", "HIDRead", export_HIDRead);\n')
            n, found=scan(r,"runtime/src",wanted)
            self.assertEqual(n,1)
            self.assertEqual(set(found),{("f","coreinit","OSInitMutex"),("f","nsyshid","HIDRead")})

if __name__=="__main__":unittest.main()
