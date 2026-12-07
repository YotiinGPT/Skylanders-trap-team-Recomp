#!/usr/bin/env python3
"""Synthetic RPX for parser/decoder CI; no proprietary bytes."""
import struct
import sys
from pathlib import Path
P=lambda *x:struct.pack(">"+"I"*len(x),*x)
base=0x02000020
names=["",".text",".fimport_coreinit",".rela.text",".symtab",".strtab",".shstrtab"]
name_table=b"\0"; name_offsets=[0]
for n in names[1:]:
    name_offsets.append(len(name_table));name_table+=n.encode()+b"\0"
st=b"\0Used\0Unused\0Leaf\0"
def sym(n,a,size,t,section):return struct.pack(">IIIBBH",n,a,size,t,0,section)
symbols=sym(0,0,0,0,0)+sym(1,0xc0100000,0,0x12,2)+sym(6,0xc0100008,0,0x12,2)+sym(13,base+8,4,0x12,1)
payloads=[b"",P(0x48000001,0x4e800020,0x4e800020),bytes(32),P(base,(1<<8)|10,0),symbols,st,name_table]
defs=[(0,0,0,0,0,0),(1,6,base,0,0,0),(0x80000002,6,0xc0100000,0,0,0),(4,0,0,4,1,12),(2,0,0,5,0,16),(3,0,0,0,0,0),(3,0,0,0,0,0)]
out=bytearray(52+40*len(names))
for i,(d,(typ,flags,addr,link,info,entsize)) in enumerate(zip(payloads,defs)):
    off=len(out) if d else 0
    out[52+i*40:92+i*40]=P(name_offsets[i],typ,flags,addr,off,len(d),link,info,4,entsize)
    out.extend(d)
out[:52]=struct.pack(">16sHHIIIIIHHHHHH",b"\x7fELF\x01\x02\x01"+bytes(9),0xfe01,20,1,base,0,52,0,52,0,0,40,len(names),6)
Path(sys.argv[1]).write_bytes(out)
