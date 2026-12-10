#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Keep the queued flag synchronized with the donor dispatcher lock.
No new thread or polling loop; retain the existing delivery path.
"""
from pathlib import Path
import sys
p=Path(sys.argv[1])
s=p.read_text()
old="""                apc = apcQueue.front();
                apcQueue.pop_front();
            }
            any = true;

            if (apc.guestApc)
                *g_memory.Translate<uint8_t>(apc.guestApc + 3) = 0; // enqueued = false"""
new="""                apc = apcQueue.front();
                apcQueue.pop_front();
                if (apc.guestApc)
                    *g_memory.Translate<uint8_t>(apc.guestApc + 3) = 0; // under dispatcher lock
            }
            any = true;"""
assert s.count(old)==1
s=s.replace(old,new,1)
old="""                const uint32_t scratch = KernelAlloc(16);
                auto* s = g_memory.Translate<u32>(scratch);"""
new="""                const uint32_t scratch = KernelAlloc(16);
                if (!scratch)
                {
                    LOGE("APC: kernel scratch allocation failed; callback not delivered");
                    continue;
                }
                auto* s = g_memory.Translate<u32>(scratch);"""
assert s.count(old)==1
s=s.replace(old,new,1)
p.write_text(s)
