#!/usr/bin/env python3
"""Isolated, relocation-free integer leaf-function AArch64 compilation research."""
import argparse, collections, ctypes, hashlib, json, pathlib, random, struct, subprocess, tempfile, zipfile, zlib
SHA='00ba8c3cf0142dfe19d7101a7a11c6694aa09bf909693dd3581ce98dbe17d923'
BLR=0x4e800020
MASK=0xffffffff

def load(path):
    path=pathlib.Path(path)
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            names=[n for n in z.infolist() if pathlib.PurePosixPath(n.filename).name.lower()=='tfbgame_cafe.rpx']
            if len(names)!=1 or names[0].file_size!=9134016:raise ValueError('Wrong RPX')
            b=z.read(names[0])
    else:b=path.read_bytes()
    if hashlib.sha256(b).hexdigest()!=SHA:raise ValueError('Only exact Trap Team USA v16 is accepted')
    h=struct.unpack_from('>16sHHIIIIIHHHHHH',b)
    sh=[struct.unpack_from('>10I',b,h[6]+i*h[11]) for i in range(h[12])]
    def data(s):
        d=b[s[4]:s[4]+s[5]]
        return zlib.decompress(d[4:]) if s[2]&0x08000000 else d
    def st(d,i):return d[i:d.index(0,i)].decode('ascii','replace')
    names=data(sh[h[13]]);labels=[st(names,s[0]) for s in sh];ti=labels.index('.text');base=sh[ti][3];text=data(sh[ti])
    sym=next(s for s in sh if s[1]==2);strings=data(sh[sym[6]]);syms=list(struct.iter_unpack('>IIIBBH',data(sym)))
    rel=set()
    for s in sh:
        if s[1]==4 and s[7]==ti:
            rel.update(off&~3 for off,_,_ in struct.iter_unpack('>IIi',data(s)))
    funcs={}
    for n,a,size,i,_,j in syms:
        if j==ti and i&15==2 and size and size%4==0 and base<=a<=base+len(text)-size:
            funcs.setdefault((a,size),[]).append(st(strings,n))
    return funcs,base,text,rel

def mask(mb,me):
    return sum(1<<(31-i) for i in range(32) if (mb<=i<=me if mb<=me else i>=mb or i<=me))

def decode(w):
    op=w>>26;d=(w>>21)&31;a=(w>>16)&31;b=(w>>11)&31;imm=w&65535;si=imm if imm<32768 else imm-65536
    if op in (14,15):return d, f'({"r[%d]"%a if a else "0u"}+{(si*(65536 if op==15 else 1))&MASK}u)'
    if op in (24,25,26,27):return a,f'(r[{d}]{"|" if op in (24,25) else "^"}{imm*(65536 if op in (25,27) else 1)}u)'
    if op==7:return d,f'(r[{a}]*{si&MASK}u)'
    if op==21 and not w&1:
        return a,f'(rol(r[{d}],{b})&{mask((w>>6)&31,(w>>1)&31)}u)'
    if op==31 and not w&1:
        xo=(w>>1)&1023
        if xo==26 and b==0:return a,f'clz(r[{d}])'
        if xo==266:return d,f'(r[{a}]+r[{b}])'
        if xo in (28,316,444):return a,f'(r[{d}]{ {28:"&",316:"^",444:"|"}[xo]}r[{b}])'
        if xo==40:return d,f'(r[{b}]-r[{a}])'
        if xo==104 and b==0:return d,f'(0u-r[{a}])'
    raise ValueError('unsupported or side-effecting instruction')

def emit(name,words):
    if not words or words[-1]!=BLR:raise ValueError('not a straight-line leaf return')
    lines=[]
    for w in words[:-1]:
        d,expr=decode(w)
        lines.append(f'    r[{d}] = {expr};')
    return f'void {name}(u32 *r) {{\n'+ '\n'.join(lines)+'\n}\n'

PREAMBLE='typedef unsigned int u32;\n_Static_assert(sizeof(u32)==4,"u32");\nstatic inline u32 rol(u32 x,unsigned n){return n?((x<<n)|(x>>(32-n))):x;}\nstatic inline u32 clz(u32 x){return x?__builtin_clz(x):32u;}\n'

def compile_probe(path,clang='clang'):
    funcs,base,text,rel=load(path)
    counts=collections.Counter(a for a,_ in funcs); bodies=[]; chosen=None; trivial=0
    for (a,size),names in sorted(funcs.items()):
        if size>64 or counts[a]!=1 or any(a+i in rel for i in range(0,size,4)):continue
        words=struct.unpack_from('>%dI'%(size//4),text,a-base)
        try:body=emit(f'leaf_{a:08x}',words)
        except ValueError:continue
        bodies.append(body);trivial+=len(words)==1
        if 'tfbPortalAlgorithms_IsAccessControlBlock' in names:chosen=a
    if chosen is None:raise RuntimeError('Portal classifier not supported')
    with tempfile.TemporaryDirectory(prefix='skylands-leaf-') as td:
        td=pathlib.Path(td);src=td/'leaf.c';obj=td/'leaf.o';host=td/'leaf.so'
        src.write_text(PREAMBLE+'\n'.join(bodies))
        subprocess.run([clang,'--target=aarch64-linux-android30','-O2','-ffreestanding','-c',str(src),'-o',str(obj)],check=True)
        h=obj.read_bytes()[:64]
        if h[:6]!=b'\x7fELF\x02\x01' or struct.unpack_from('<HH',h,16)!=(1,183):raise RuntimeError('Not AArch64 ELF relocatable object')
        subprocess.run([clang,'-O2','-shared','-fPIC',str(src),'-o',str(host)],check=True)
        lib=ctypes.CDLL(str(host));call=getattr(lib,f'leaf_{chosen:08x}');call.argtypes=[ctypes.POINTER(ctypes.c_uint32)];call.restype=None
        rng=random.Random(16);values=list(range(256))+[rng.getrandbits(32) for _ in range(4096)]
        for x in values:
            r=(ctypes.c_uint32*32)();r[3]=x;call(r)
            if r[3]!=int((x&3)==3):raise RuntimeError(f'Portal classifier mismatch at {x}')
        return {'rpx_sha256':SHA,'unique_sized_symbol_ranges':len(funcs),'translated_leaf_ranges':len(bodies),'return_only_ranges':trivial,'nontrivial_leaf_ranges':len(bodies)-trivial,'aarch64_object_bytes':obj.stat().st_size,'target':'aarch64-linux-android30','elf_machine':183,'host_classifier_cases':len(values),'host_classifier':'tfbPortalAlgorithms_IsAccessControlBlock','native_arm64_execution_tested':False,'complete_game_compiled':False}

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('rpx');p.add_argument('--clang',default='clang');p.add_argument('--output',type=pathlib.Path,required=True);a=p.parse_args();report=compile_probe(a.rpx,a.clang);a.output.write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report,indent=2))
