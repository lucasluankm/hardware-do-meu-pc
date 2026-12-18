#!/usr/bin/env bash
# Build do APK "Hardware do meu PC" sem Gradle:
#   aapt2 (recursos+manifesto) -> javac -> d8 (dex) -> zipalign -> apksigner
#
# Pré-requisitos (mesmos dos outros APKs do Lucas, em ~/workspace/tools):
#   - JDK 17                      -> ~/workspace/tools/jdk
#   - Android platform 34         -> ~/workspace/tools/android-sdk/platforms/android-34
#   - Android build-tools 34.0.0  -> ~/workspace/tools/android-sdk/build-tools/34.0.0
#
# Versão nova: ajuste VERSION_NAME/VERSION_CODE abaixo (ou por variável de
# ambiente) E a constante APP_VERSION (assets/index.html). O script confere
# se batem. O Java lê a versão instalada do Android (sem constante).
set -euo pipefail

cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk}"
ANDROID_SDK="${ANDROID_SDK:-$HOME/workspace/tools/android-sdk}"
BT="$ANDROID_SDK/build-tools/34.0.0"
ANDROID_JAR="$ANDROID_SDK/platforms/android-34/android.jar"
OUT_DIR="${OUT_DIR:-$HOME/workspace/your_files/hardware-do-meu-pc-apk}"
VERSION_NAME="${VERSION_NAME:-2.0}"
VERSION_CODE="${VERSION_CODE:-5}"
APK="$OUT_DIR/HardwareDoMeuPC-v$VERSION_NAME.apk"

# Chave própria deste app: fica NESTA pasta, fora de qualquer publicação
# (ver .gitignore). É ela que permite atualizar por cima mantendo os dados.
# Nunca suba o arquivo .keystore para o GitHub.
KEYSTORE="${KEYSTORE:-$PWD/hardware-release.keystore}"
KEY_ALIAS="${KEY_ALIAS:-hardware}"
# Senhas da chave: fora do código publicado. Ficam em .keystore-pass.env
# (gitignored, nesta pasta) ou nas variáveis de ambiente.
if [ -f "$PWD/.keystore-pass.env" ]; then . "$PWD/.keystore-pass.env"; fi
: "${KEYSTORE_PASSWORD:?defina KEYSTORE_PASSWORD ou crie .keystore-pass.env}"
: "${KEY_PASSWORD:=$KEYSTORE_PASSWORD}"
KEYSTORE_PASSWORD="${KEYSTORE_PASSWORD:-}"
KEY_PASSWORD="${KEY_PASSWORD:-}"

export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

echo "== conferindo consistência de versão =="
JS_VERSION="$(grep -o 'APP_VERSION = "[^"]*"' assets/index.html | head -1 | cut -d'"' -f2)"
if [ "$JS_VERSION" != "$VERSION_NAME" ]; then
  echo "ERRO: VERSION_NAME=$VERSION_NAME, APP_VERSION=$JS_VERSION" >&2
  echo "Ajuste os três para a mesma versão antes de buildar." >&2
  exit 1
fi
MANIFEST_NAME="$(grep -o 'android:versionName="[^"]*"' AndroidManifest.xml | head -1 | cut -d'"' -f2)"
MANIFEST_CODE="$(grep -o 'android:versionCode="[^"]*"' AndroidManifest.xml | head -1 | cut -d'"' -f2)"
if [ "$MANIFEST_NAME" != "$VERSION_NAME" ] || [ "$MANIFEST_CODE" != "$VERSION_CODE" ]; then
  echo "ERRO: manifesto versionName=$MANIFEST_NAME versionCode=$MANIFEST_CODE, esperado $VERSION_NAME/$VERSION_CODE" >&2
  exit 1
fi
echo "versão $VERSION_NAME (code $VERSION_CODE) consistente"

rm -rf build
mkdir -p build/compiled build/classes build/dex build/test-classes "$OUT_DIR"

echo "== testes JVM (comparação de versões) =="
javac -encoding UTF-8 -d build/test-classes \
  src/com/lucas/hardware/VersionCompare.java \
  tests/VersionCompareTest.java
java -cp build/test-classes VersionCompareTest

echo "== aapt2 compile (recursos) =="
"$BT/aapt2" compile --dir res -o build/compiled/res.zip

echo "== aapt2 link (manifesto + assets) =="
"$BT/aapt2" link \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  -A assets \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  -o build/unsigned.apk \
  build/compiled/res.zip

echo "== javac =="
find src -name '*.java' > build/sources.txt
javac -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

echo "== d8 (dex) =="
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 \
  --output build/dex \
  $(find build/classes -name '*.class')

echo "== empacotar classes.dex =="
cp build/unsigned.apk build/with-dex.apk
(cd build/dex && zip -q ../with-dex.apk classes.dex)

echo "== zipalign =="
"$BT/zipalign" -f 4 build/with-dex.apk build/aligned.apk

if [ ! -f "$KEYSTORE" ]; then
  echo "== gerando chave de assinatura do app =="
  keytool -genkeypair -keystore "$KEYSTORE" \
    -storepass "$KEYSTORE_PASSWORD" -keypass "$KEY_PASSWORD" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Hardware do meu PC,O=Lucas,C=BR" >/dev/null 2>&1
fi

echo "== apksigner =="
"$BT/apksigner" sign \
  --ks "$KEYSTORE" --ks-pass "pass:$KEYSTORE_PASSWORD" \
  --ks-key-alias "$KEY_ALIAS" --key-pass "pass:$KEY_PASSWORD" \
  --out "$APK" \
  build/aligned.apk

echo "== verificação =="
"$BT/apksigner" verify --verbose "$APK" > build/verify.txt
sed -n '1,5p' build/verify.txt
"$BT/aapt2" dump badging "$APK" > build/badging.txt
sed -n '1,10p' build/badging.txt
"$BT/aapt2" dump permissions "$APK"
ls -lh "$APK"
sha256sum "$APK"
echo "OK: $APK"
