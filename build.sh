#!/usr/bin/env bash
# Builds Arc Home without the Android SDK: javac -> dx -> hand-written binary manifest -> zip -> apksig.
# Needs: JDK 17+, python3, and in $TOOLS: android.jar (API 33), dalvik-dx-16.0.1.jar, apksig-2.3.0.jar.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
TOOLS="${TOOLS:-$HOME/arc-tools}"
VERSION_CODE="${VERSION_CODE:-32}"
VERSION_NAME="${VERSION_NAME:-0.22.1}"
OUT="${OUT:-$HERE/out}"
KEYSTORE="${KEYSTORE:-$HERE/signing/arc-home.p12}"
KEYPASS="${KEYPASS:-arc-home}"

rm -rf "$OUT/tmp" && mkdir -p "$OUT/tmp/classes" "$OUT/tmp/apk"
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$TOOLS/android.jar" \
  -d "$OUT/tmp/classes" $(find "$HERE/src" -name '*.java')
java -cp "$TOOLS/dalvik-dx-16.0.1.jar" com.android.dx.command.Main --dex --min-sdk-version=26 \
  --output="$OUT/tmp/apk/classes.dex" "$OUT/tmp/classes"
python3 "$HERE/build-tools/axml.py" "$OUT/tmp/apk/AndroidManifest.xml" "$VERSION_CODE" "$VERSION_NAME"
(cd "$OUT/tmp/apk" && rm -f ../unsigned.apk && zip -q -X ../unsigned.apk AndroidManifest.xml classes.dex)

if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storetype PKCS12 -storepass "$KEYPASS" -alias arc \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Arc Home" >/dev/null
fi
mkdir -p "$OUT/tmp/sign"
javac -nowarn -cp "$TOOLS/apksig-2.3.0.jar" -d "$OUT/tmp/sign" "$HERE/build-tools/Sign.java"
java --add-exports java.base/sun.security.x509=ALL-UNNAMED --add-exports java.base/sun.security.pkcs=ALL-UNNAMED --add-exports java.base/sun.security.util=ALL-UNNAMED --add-opens java.base/sun.security.x509=ALL-UNNAMED -cp "$TOOLS/apksig-2.3.0.jar:$OUT/tmp/sign" Sign "$KEYSTORE" "$KEYPASS" "$OUT/tmp/unsigned.apk" "$OUT/arc-home-$VERSION_NAME.apk"
echo "Built $OUT/arc-home-$VERSION_NAME.apk"
