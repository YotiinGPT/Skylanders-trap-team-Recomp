import ctypes
import pathlib
import shutil
import struct
import subprocess
import tempfile
import unittest
from types import SimpleNamespace
import sys
import leaf_compile as leaf

sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"recomp"))
from analyze import Program

class LeafTests(unittest.TestCase):
    def test_mask(self):
        self.assertEqual(leaf.mask(0,31),0xffffffff)
        self.assertEqual(leaf.mask(30,31),3)
        self.assertEqual(leaf.mask(30,1),0xc0000003)
    def test_reject_side_effects(self):
        for words in ([0x48000001,leaf.BLR],[0x80640000,leaf.BLR],[0x546007bf,leaf.BLR],[0x38600001]):
            with self.assertRaises(ValueError):leaf.emit("test",words)
    def test_symbol_seed(self):
        p=Program.__new__(Program)
        p.text=object();p.text_lo=0x100;p.text_hi=0x110;p.entry=0x100
        p.words=[leaf.BLR]*4;p.import_calls={};p.undef_calls=set();p.code_refs={}
        p.rpx=SimpleNamespace(symbols=[SimpleNamespace(type=2,section=p.text,value=0x108,size=4),
            SimpleNamespace(type=2,section=p.text,value=0x110,size=4)])
        self.assertEqual(p.discover(),[0x100])
        self.assertEqual(p.discover(seed_symbols=True),[0x100,0x108])
    @unittest.skipUnless(shutil.which("clang"),"clang required")
    def test_synthetic_arm_object(self):
        with tempfile.TemporaryDirectory() as td:
            d=pathlib.Path(td);s=d/"test.c";o=d/"test.o";h=d/"test.so"
            s.write_text(leaf.PREAMBLE+leaf.emit("test_add",[0x38630007,leaf.BLR]))
            subprocess.run(["clang","--target=aarch64-linux-android30","-O2","-ffreestanding","-c",str(s),"-o",str(o)],check=True)
            self.assertEqual(struct.unpack_from("<HH",o.read_bytes(),16),(1,183))
            subprocess.run(["clang","-shared","-fPIC",str(s),"-o",str(h)],check=True)
            f=ctypes.CDLL(str(h)).test_add;f.argtypes=[ctypes.POINTER(ctypes.c_uint32)];f.restype=None
            regs=(ctypes.c_uint32*32)();regs[3]=0xfffffffe;f(regs);self.assertEqual(regs[3],5)

if __name__=="__main__":unittest.main()
