#!/usr/bin/env bash
# Install only the private interpreter for the original MP-1.0-Linux64 binding.
set -euo pipefail
umask 077
base="$HOME/.local/share/sakmp-1.0"
runtime="$base/python/bin/python2.7"
mkdir -p "$base"
cd "$base"
if [[ ! -x "$runtime" ]]; then
    archive=Python-2.7.18.tar.xz
    if [[ ! -f "$archive" ]]; then
        curl -fsSL --retry 2 --max-time 130 "https://www.python.org/ftp/python/2.7.18/$archive" -o "$archive"
    fi
    echo "b62c0e7937551d0cc02b8fd5cb0f544f9405bafc9a54d3808ed4594812edef43  $archive" | sha256sum --check -
    builddir=$(mktemp -d "$base/build-XXXXXXXX")
    tar -xJf "$archive" -C "$builddir"
    cd "$builddir/Python-2.7.18"
    ./configure --prefix="$base/python" --without-ensurepip --enable-unicode=ucs4
    make -j6
    make altinstall
fi
mkdir -p "$base/locale"
if [[ ! -d "$base/locale/en_US.utf8" ]]; then
    localedef --no-archive -i en_US -f UTF-8 "$base/locale/en_US.utf8"
fi
unshare --user --map-current-user --net -- env -i LANG=en_US.UTF-8 LOCPATH="$base/locale" \
    "$runtime" -E -S -B -c 'import sys, json, hashlib, locale; assert sys.version_info[:3] == (2,7,18); print(locale.setlocale(locale.LC_ALL, "en_US.UTF-8")); print(sys.executable)'
sha256sum "$runtime"
