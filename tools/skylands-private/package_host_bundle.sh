#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Only run on a clean public-source host build. No XEX or generated game code.
set -euo pipefail
sdk="$(realpath "${1:?SDK checkout}")"
out="$(realpath -m "${2:?new output directory}")"
rev=6126550abb9f863b06f1382323abfe5e3bbad4b0
title_rev=1e331c308f97e40d1c3bf5b9c9482e3cbce9bf51
test "$(git -C "$sdk" rev-parse HEAD)" = "$rev"
test -z "$(git -C "$sdk" status --porcelain --untracked-files=no)"
test ! -e "$out"
mkdir -p "$out"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
git init -q "$tmp/title"
git -C "$tmp/title" remote add origin https://github.com/tsapZ/TrapTeamRecomp.git
git -C "$tmp/title" fetch --depth=1 origin "$title_rev"
git -C "$tmp/title" checkout --detach FETCH_HEAD
test "$(git -C "$tmp/title" rev-parse HEAD)" = "$title_rev"
test "$(git -C "$tmp/title" ls-tree HEAD thirdparty/rexglue-sdk | awk '{print $3}')" = "$rev"
# Archive only public tracked project source, excluding installer binaries.
git -C "$tmp/title" archive --format=tar "$title_rev" -- CMakeLists.txt generated config src docs rom trapteamrecomp_manifest.toml trapteamrecomp.toml.example LICENSE README.md | gzip -n > "$out/trapteam-public.tar.gz"
# SDK source and all pinned dependency sources, including FFmpeg/libmspack,
# supplied for license notices and rebuilding/relinking the open-source tools.
git -C "$sdk" ls-files --recurse-submodules -z > "$tmp/sdk-files"
tar -C "$sdk" --null --no-recursion -T "$tmp/sdk-files" -czf "$out/rexglue-corresponding-source.tar.gz"
cp "$sdk/LICENSE" "$out/SDK-LICENSE.txt"
cp "$sdk/out/linux-amd64/rexglue" "$sdk/out/linux-amd64/librexruntime.so" "$out/"
cp "$(dirname "${BASH_SOURCE[0]}")/build_host_rexglue.sh" "$out/rebuild-host.sh"
# Test the staged tool in its new directory, not the original build tree.
(cd "$out"; env -u LD_LIBRARY_PATH LD_LIBRARY_PATH="$out" ./rexglue codegen --help)
printf '%s\n' "$rev" > "$out/sdk-revision.txt"
printf '%s\n' "$title_rev" > "$out/title-revision.txt"
cat > "$out/README.txt" <<'EOF'
Skylands host codegen kit: Linux x86-64, Ubuntu 24.04 build, Clang 20.
This is the open-source tool and public project source, NOT a game or APK.
Requires compatible Linux glibc, libstdc++, X11/Wayland runtime libraries.
The included corresponding SDK/dependency sources retain upstream licenses.
Rebuild instructions: rebuild-host.sh (pinned source, compiler flags), or
extract corresponding-source and run the same cmake configure/build steps
in that source tree. Users may modify/rebuild the libraries and replace
librexruntime.so. No proprietary game binary is included.
Use prepare_private_codegen.py --host-bundle with this extracted directory.
Do not publish the output of title codegen or the owner's XEX.
EOF
(cd "$out"; sha256sum rexglue librexruntime.so trapteam-public.tar.gz rexglue-corresponding-source.tar.gz sdk-revision.txt title-revision.txt SDK-LICENSE.txt rebuild-host.sh README.txt > SHA256SUMS)
