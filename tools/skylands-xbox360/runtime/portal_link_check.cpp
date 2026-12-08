// SPDX-License-Identifier: MIT
// Link actual production portal without any guest title code.
#include "portal_rex/portal_rex.h"
extern "C" __attribute__((visibility("default")))
void skylands_portal_link_check(const char* private_figures_directory) {
    skylanders::InstallPortal(private_figures_directory);
}
