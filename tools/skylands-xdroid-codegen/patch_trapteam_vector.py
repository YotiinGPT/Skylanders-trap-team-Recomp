#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Additional integer VMX emitters for the pinned XDroid360-patched XenonRecomp.
No title code or addresses. Applies once to recompiler.cpp, after donor patch.
"""
import sys
from pathlib import Path
p=Path(sys.argv[1]); s=p.read_text()
anchor='    case PPC_INST_VAVGSW:\n'
assert s.count(anchor)==1
patch=r'''    // Skylands: missing integer VMX operations. Vector storage is fully reversed
    // in PPCVRegister; lane-wise integer operations preserve that representation.
    case PPC_INST_VSRAH:
        for (size_t i = 0; i < 8; i++)
            println("\t{}.s16[{}] = {}.s16[{}] >> ({}.u16[{}] & 0xF);", v(insn.operands[0]), i, v(insn.operands[1]), i, v(insn.operands[2]), i);
        break;
    case PPC_INST_VSPLTISH:
        println("\tsimde_mm_store_si128((simde__m128i*){}.u16, simde_mm_set1_epi16(int16_t(0x{:X})));", v(insn.operands[0]), insn.operands[1]);
        break;
    case PPC_INST_VAVGUH:
        println("\tsimde_mm_store_si128((simde__m128i*){}.u16, simde_mm_avg_epu16(simde_mm_load_si128((simde__m128i*){}.u16), simde_mm_load_si128((simde__m128i*){}.u16)));", v(insn.operands[0]), v(insn.operands[1]), v(insn.operands[2]));
        break;
    case PPC_INST_VMINUH:
        println("\tsimde_mm_store_si128((simde__m128i*){}.u16, simde_mm_min_epu16(simde_mm_load_si128((simde__m128i*){}.u16), simde_mm_load_si128((simde__m128i*){}.u16)));", v(insn.operands[0]), v(insn.operands[1]), v(insn.operands[2]));
        break;
    case PPC_INST_VMAXUH:
        println("\tsimde_mm_store_si128((simde__m128i*){}.u16, simde_mm_max_epu16(simde_mm_load_si128((simde__m128i*){}.u16), simde_mm_load_si128((simde__m128i*){}.u16)));", v(insn.operands[0]), v(insn.operands[1]), v(insn.operands[2]));
        break;
    case PPC_INST_VCMPGTSB:
        println("\tsimde_mm_store_si128((simde__m128i*){}.u8, simde_mm_cmpgt_epi8(simde_mm_load_si128((simde__m128i*){}.u8), simde_mm_load_si128((simde__m128i*){}.u8)));", v(insn.operands[0]), v(insn.operands[1]), v(insn.operands[2]));
        if (strchr(insn.opcode->name, '.'))
            println("\t{}.setFromMask(simde_mm_load_si128((simde__m128i*){}.u8), 0xFFFF);", cr(6), v(insn.operands[0]));
        break;
    case PPC_INST_VSUBUBM:
        println("\tsimde_mm_store_si128((simde__m128i*){}.u8, simde_mm_sub_epi8(simde_mm_load_si128((simde__m128i*){}.u8), simde_mm_load_si128((simde__m128i*){}.u8)));", v(insn.operands[0]), v(insn.operands[1]), v(insn.operands[2]));
        break;
    case PPC_INST_VSRO:
    case PPC_INST_VSRO128:
        // Right shift by bytes, inverse of the donor VSLO. Compute in a temporary
        // so vD aliasing either source does not corrupt the operation.
        println("\t{}.u32 = ({}.u8[0] >> 3) & 0xF;", temp(), v(insn.operands[2]));
        println("\tfor (uint32_t i = 0; i < 16; i++) {}.u8[i] = i + {}.u32 < 16 ? {}.u8[i + {}.u32] : 0;", vTemp(), temp(), v(insn.operands[1]), temp());
        println("\t{} = {};", v(insn.operands[0]), vTemp());
        break;

'''
for op in ['VSRAH','VSPLTISH','VAVGUH','VMINUH','VMAXUH','VCMPGTSB','VSUBUBM','VSRO','VSRO128']:
 assert f'case PPC_INST_{op}:' not in s, op
p.write_text(s.replace(anchor,patch+anchor,1))
