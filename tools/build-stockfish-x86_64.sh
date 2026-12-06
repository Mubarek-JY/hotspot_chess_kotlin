#!/usr/bin/env bash
# Build a static x86_64 Stockfish binary for the Android emulator.
#
# Why this exists
# ---------------
# The official Stockfish release ships Android ARM binaries. Under the x86_64
# emulator's ARM translation layer those binaries segfault, so the emulator
# needs a native x86_64 engine. This script builds one from source.
#
# The Android app sandbox kills glibc's clone3/rseq startup path with an
# uncatchable SIGSYS. musl libc threads use the legacy clone syscall, which the
# sandbox allows, so the engine is compiled against musl and linked statically.
#
# The result is copied to app/src/debug/jniLibs/x86_64/libstockfish.so. That
# directory only feeds debug APKs, so release builds stay ARM-only.
#
# Usage
# -----
#   tools/build-stockfish-x86_64.sh
#
# Optional environment variables:
#   STOCKFISH_BUILD_DIR  Work directory            (default: .stockfish-build)
#   STOCKFISH_TAG        Stockfish release tag     (default: sf_19)
#   CLANGXX              clang++ executable        (default: clang++)
#   JOBS                 Parallel build jobs       (default: nproc)
#
# Requirements: bash, curl, tar, make, a host C compiler, clang/clang++, lld.
#
# Stockfish is GPL-3.0-or-later. Source: https://github.com/official-stockfish/Stockfish
# The NNUE network is downloaded by Stockfish's own build script.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${STOCKFISH_BUILD_DIR:-$ROOT/.stockfish-build}"
TAG="${STOCKFISH_TAG:-sf_19}"
SRC="$WORK/Stockfish-$TAG"
OUT="$ROOT/app/src/debug/jniLibs/x86_64"

MUSL_VERSION=1.2.5
MUSL="$WORK/musl"
ALPINE="$WORK/alpine"
ALPINE_BASE="https://dl-cdn.alpinelinux.org/alpine/v3.20/main/x86_64"
ALPINE_PACKAGES=(
  "libc++-dev-17.0.6-r1.apk"
  "libc++-static-17.0.6-r1.apk"
  "libunwind-dev-1.8.1-r0.apk"
  "libunwind-static-1.8.1-r0.apk"
  "xz-static-5.8.3-r0.apk"
)

CLANGXX="${CLANGXX:-clang++}"
JOBS="${JOBS:-$(nproc)}"

die() { echo "error: $*" >&2; exit 1; }

fetch() {
  curl -fsSL --retry 3 --retry-delay 2 --connect-timeout 20 "$@"
}

require() {
  command -v "$1" >/dev/null 2>&1 || die "missing required command: $1"
}

require curl
require tar
require make
require "$CLANGXX"
require ld.lld

mkdir -p "$WORK"

# ---------------------------------------------------------------------------
# 1. Stockfish source
# ---------------------------------------------------------------------------
# GitHub tarballs are frequently throttled. jsDelivr mirrors the repository
# file-by-file and is reliable, so fetch the source files listed by its API.
if [ ! -f "$SRC/src/Makefile" ]; then
  echo "==> Fetching Stockfish $TAG source via jsDelivr"
  rm -rf "$SRC"
  mkdir -p "$SRC"
  fetch "https://data.jsdelivr.com/v1/packages/gh/official-stockfish/Stockfish@$TAG?structure=flat" \
    | grep -oE '"name": *"/(src|scripts)/[^"]+"' \
    | sed -E 's/.*"(\/[^"]+)"/\1/' \
    > "$WORK/source-files.txt"
  [ -s "$WORK/source-files.txt" ] || die "jsDelivr returned no source files"

  while IFS= read -r path; do
    mkdir -p "$SRC$(dirname "$path")"
    fetch -o "$SRC$path" \
      "https://cdn.jsdelivr.net/gh/official-stockfish/Stockfish@$TAG$path"
  done < "$WORK/source-files.txt"

  [ -f "$SRC/src/Makefile" ] || die "Stockfish source download is incomplete"
  [ -f "$SRC/scripts/net.sh" ] || die "Stockfish net script is missing"
fi

# ---------------------------------------------------------------------------
# 2. musl libc
# ---------------------------------------------------------------------------
if [ ! -f "$MUSL/lib/libc.a" ]; then
  echo "==> Building musl $MUSL_VERSION"
  if [ ! -f "$WORK/musl-$MUSL_VERSION.tar.gz" ]; then
    fetch -o "$WORK/musl-$MUSL_VERSION.tar.gz" \
      "https://musl.libc.org/releases/musl-$MUSL_VERSION.tar.gz"
  fi
  rm -rf "$WORK/musl-$MUSL_VERSION"
  tar -xzf "$WORK/musl-$MUSL_VERSION.tar.gz" -C "$WORK"
  (
    cd "$WORK/musl-$MUSL_VERSION"
    ./configure --prefix="$MUSL" --disable-shared >/dev/null
    make -j"$JOBS" >/dev/null
    make install >/dev/null
  )
fi

# ---------------------------------------------------------------------------
# 3. libc++ / libunwind for musl
# ---------------------------------------------------------------------------
# Alpine publishes libc++ and libunwind already built against musl. Reusing
# those static archives is much faster than bootstrapping libc++ from source.
if [ ! -f "$ALPINE/usr/lib/libc++.a" ] || [ ! -f "$ALPINE/usr/lib/libunwind.a" ] \
   || [ ! -f "$ALPINE/usr/lib/liblzma.a" ]; then
  echo "==> Fetching Alpine libc++ / libunwind packages"
  mkdir -p "$WORK/pkgs" "$ALPINE"
  for pkg in "${ALPINE_PACKAGES[@]}"; do
    fetch -o "$WORK/pkgs/$pkg" "$ALPINE_BASE/$pkg"
    tar -xzf "$WORK/pkgs/$pkg" -C "$ALPINE" 2>/dev/null || true
  done
  [ -f "$ALPINE/usr/lib/libc++.a" ] || die "libc++.a was not extracted"
  [ -f "$ALPINE/usr/lib/libunwind.a" ] || die "libunwind.a was not extracted"
  [ -f "$ALPINE/usr/lib/liblzma.a" ] || die "liblzma.a was not extracted"
fi

# ---------------------------------------------------------------------------
# 4. Treat the static build like Android for Stockfish's OS guards
# ---------------------------------------------------------------------------
# Defining __ANDROID__ would make libc++ choose bionic-only locale headers.
# Instead, add a private macro to the guards that already exist for Android.
# This disables NUMA and shared-memory paths that use syscalls the app sandbox
# blocks, while libc++ still sees a normal musl target.
if ! grep -q 'SF_STATIC_ANDROID' "$SRC/src/shm.h"; then
  echo "==> Patching Stockfish OS guards for the static musl build"
  find "$SRC/src" \( -name '*.cpp' -o -name '*.h' \) -print0 \
    | xargs -0 sed -i \
        's/defined(__ANDROID__)/(defined(__ANDROID__) || defined(SF_STATIC_ANDROID))/g'
fi

# ---------------------------------------------------------------------------
# 5. Compiler wrapper
# ---------------------------------------------------------------------------
WRAPPER="$WORK/musl-clang++"
CLANGXX_PATH="$(command -v "$CLANGXX")"
cat > "$WRAPPER" <<EOF
#!/bin/sh
# Static x86_64-linux-musl C++ compiler used by the Stockfish build.
set -e
CXX="$CLANGXX_PATH"
SYSROOT="$MUSL"
ALPINE="$ALPINE"

FLAGS="--target=x86_64-linux-musl --sysroot=\$SYSROOT -nostdinc++ \\
-isystem \$ALPINE/usr/include/c++/v1 -isystem \$SYSROOT/include"
LIBS="-L\$ALPINE/usr/lib -L\$SYSROOT/lib -static -lc++ -lc++abi -lunwind -llzma -lm"

case " \$* " in
    *" -c "*|*" -E "*|*" -S "*|*" -M "*|*" -MM "*)
        exec \$CXX \$FLAGS "\$@"
        ;;
esac

exec \$CXX \$FLAGS "\$@" \$LIBS
EOF
chmod +x "$WRAPPER"

# ---------------------------------------------------------------------------
# 6. Build and install
# ---------------------------------------------------------------------------
echo "==> Building Stockfish (this takes a few minutes)"
make -C "$SRC/src" clean >/dev/null
make -C "$SRC/src" -j"$JOBS" build \
  ARCH=x86-64 COMP=clang \
  COMPCXX="$WRAPPER" \
  EXTRACXXFLAGS="-DSF_STATIC_ANDROID" \
  EXTRALDFLAGS="-static"

STRIP=strip
if command -v llvm-strip >/dev/null 2>&1; then
  STRIP=llvm-strip
fi

mkdir -p "$OUT"
"$STRIP" --strip-all "$SRC/src/stockfish" -o "$OUT/libstockfish.so"
chmod 755 "$OUT/libstockfish.so"

if [ "$(uname -s)" = "Linux" ] && [ "$(uname -m)" = "x86_64" ]; then
  printf 'uci\nquit\n' | "$OUT/libstockfish.so" 2>/dev/null | grep -q 'id name Stockfish' \
    || die "the built binary did not answer the UCI handshake"
fi

echo "==> Done: $OUT/libstockfish.so ($(du -h "$OUT/libstockfish.so" | cut -f1))"
echo "    Build the emulator APK with: ./gradlew :app:assembleDebug"
echo "    Install: adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk"
