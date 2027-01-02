#!/usr/bin/env bash
# Table test for verify-bundle-signature.sh. Runs in CI Gate (pr-checks.yml) and locally:
#   bash .github/scripts/verify-bundle-signature-test.sh
#
# It signs a small zip with two throwaway keys created in a temporary directory, deleted at the end.
# Needs a JDK (keytool, jarsigner, jar).

set -u

SCRIPT="$(cd "$(dirname "$0")" && pwd)/verify-bundle-signature.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
cd "$WORK" || exit 1

passed=0
failed=0

# check <description> <expected exit code> <text expected in the output> <fingerprint> <bundle>
check() {
  local output code
  output=$(UPLOAD_CERT_SHA256="$4" bash "$SCRIPT" "$5" 2>&1)
  code=$?
  if [[ "$code" == "$2" && "$output" == *"$3"* ]]; then
    passed=$((passed + 1))
  else
    failed=$((failed + 1))
    printf 'FAIL: %s\n  expected: exit %s with "%s"\n  actual:   exit %s with "%s"\n' "$1" "$2" "$3" "$code" "$output" >&2
  fi
}

# The password only protects keys that live as long as this test.
PASSWORD=throwaway
new_key() {
  keytool -genkeypair -keystore "$1.p12" -storetype PKCS12 -storepass "$PASSWORD" -alias "$1" \
    -keyalg EC -groupname secp256r1 -validity 2 -dname "CN=$1" > /dev/null 2>&1
}
fingerprint() {
  keytool -J-Duser.language=en -list -v -keystore "$1.p12" -storepass "$PASSWORD" |
    sed -n 's/^[[:space:]]*SHA256:[[:space:]]*//p' | tr -d '\r'
}
sign() {
  jarsigner -keystore "$1.p12" -storepass "$PASSWORD" "$2" "$1" > /dev/null 2>&1
}

new_key upload && new_key other || { echo "FAIL: no se pudieron crear las claves de prueba" >&2; exit 1; }
UPLOAD=$(fingerprint upload)
OTHER=$(fingerprint other)

echo one > one.txt
echo two > two.txt
jar --create --file unsigned.aab one.txt
cp unsigned.aab signed.aab
sign upload signed.aab

cp signed.aab extra.aab
jar --update --file extra.aab two.txt

cp signed.aab changed.aab
echo tampered > one.txt
jar --update --file changed.aab one.txt

cp signed.aab two-signers.aab
sign other two-signers.aab

check "expected certificate" 0 "Firma correcta" "$UPLOAD" signed.aab
check "fingerprint without colons" 0 "Firma correcta" "${UPLOAD//:/}" signed.aab
check "lowercase fingerprint" 0 "Firma correcta" "${UPLOAD,,}" signed.aab
lowercase_plain="${UPLOAD//:/}"
check "lowercase without colons" 0 "Firma correcta" "${lowercase_plain,,}" signed.aab
check "another certificate" 1 "otro certificado" "$OTHER" signed.aab
check "the error shows the certificate found" 1 "Encontrado: ${UPLOAD//:/}" "$OTHER" signed.aab
check "unsigned bundle" 1 "no está firmado" "$UPLOAD" unsigned.aab
check "content changed after signing" 1 "no es válida" "$UPLOAD" changed.aab
check "entry added after signing" 1 "no cubre la firma" "$UPLOAD" extra.aab
check "two signers" 1 "un solo certificado" "$UPLOAD" two-signers.aab
check "empty fingerprint" 1 "no está configurada" "" signed.aab
check "malformed fingerprint" 1 "no es una huella" "AB:CD" signed.aab
check "missing bundle" 1 "No existe" "$UPLOAD" missing.aab

echo "verify-bundle-signature: $passed passed, $failed failed"
[[ "$failed" -eq 0 ]]
