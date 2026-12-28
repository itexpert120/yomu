#!/bin/bash
# Builds libptts_ffi.so (Phonon's C library, MIT or Apache-2.0) into app/src/main/jniLibs.
# Needs Rust, cargo-ndk (`cargo install cargo-ndk`) and ANDROID_NDK_HOME (NDK 28 or later).
# Usage: tools/phonon/build.sh <empty scratch directory>
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
git clone --depth 1 --branch v0.10.2 https://github.com/gradium-ai/xn-ptts "$1"
cd "$1"
[ "$(git rev-parse HEAD)" = 17250de1522f56e047f6ea9517011ab74c2481f8 ]
bash android/build.sh
mkdir -p "$root/app/src/main/jniLibs"
cp -r android/jniLibs/. "$root/app/src/main/jniLibs/"
