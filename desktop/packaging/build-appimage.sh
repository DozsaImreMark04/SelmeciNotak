#!/bin/sh
# Wraps the output of :desktop:createDistributable into a single AppImage.
# Usage: build-appimage.sh <version>    (needs curl and a Linux x86_64 machine)
set -eu

version=$1
desktop=$(cd "$(dirname "$0")/.." && pwd)
build=$desktop/build/appimage
app=$desktop/build/compose/binaries/main/app/SelmeciNotak
out=$desktop/build/SelmeciNotak-v$version-x86_64.AppImage

rm -rf "$build/AppDir"
mkdir -p "$build/AppDir/usr"
cp -r "$app/." "$build/AppDir/usr/"
cp "$desktop/src/main/resources/icon.png" "$build/AppDir/selmeci-notak.png"
ln -s usr/bin/SelmeciNotak "$build/AppDir/AppRun"

cat > "$build/AppDir/selmeci-notak.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Selmeci Nóták
Comment=Selmeci diákdalok szöveggel, kottával és felvételekkel
Exec=SelmeciNotak
Icon=selmeci-notak
Categories=AudioVideo;Audio;Player;
EOF

tool=$build/appimagetool
if [ ! -x "$tool" ]; then
    curl -fL -o "$tool" https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage
    chmod +x "$tool"
fi

# Build machines often have no FUSE, so let the tool unpack itself instead of mounting
APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 "$tool" --no-appstream "$build/AppDir" "$out"
echo "$out"
