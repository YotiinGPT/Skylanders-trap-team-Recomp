// SPDX-License-Identifier: MIT
// Build against generated Trap Team ppc_config.h and the donor build_info.h.
// Retain donor's ABI name; values are always from the generated title.
// No title bytes or hard-coded guest addresses.
#include "ppc_config.h"
#include "build_info.h"
extern PPCFuncMapping PPCFuncMappings[];
extern const DaoBuildInfo DaoBuildDisc = {
    uint32_t(PPC_IMAGE_BASE), uint32_t(PPC_IMAGE_SIZE),
    uint32_t(PPC_CODE_BASE), uint32_t(PPC_CODE_SIZE), PPCFuncMappings
};
