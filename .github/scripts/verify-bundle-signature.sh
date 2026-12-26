#!/usr/bin/env bash
# Checks that an Android App Bundle is signed with the expected upload key, not just signed.
#   android-bundle.yml runs it on every signed bundle, before it is uploaded anywhere.
#
# Usage:
#   verify-bundle-signature.sh <bundle.aab>
#
# Input (environment):
#   UPLOAD_CERT_SHA256   SHA-256 fingerprint of the upload certificate, as keytool prints it. Colons and
#                        case do not matter. It is public data: every signed bundle carries the certificate.
#
# Fails if the bundle is unsigned, was changed after signing, has entries outside the signature, or is
# signed with any other certificate.

set -euo pipefail

die() {
  echo "::error::$*" >&2
  exit 1
}

# The messages of the JDK tools are translated: English is forced so they can be matched.
ENGLISH=(-J-Duser.language=en -J-Duser.country=US)

bundle="${1:-}"
[[ -n "$bundle" ]] || die "Uso: verify-bundle-signature.sh <bundle.aab>"
[[ -f "$bundle" ]] || die "No existe el bundle $bundle."

[[ -n "${UPLOAD_CERT_SHA256:-}" ]] || die "UPLOAD_CERT_SHA256 no está configurada. Ver docs/publicacion.md."
expected=$(tr -d ':[:space:]' <<<"$UPLOAD_CERT_SHA256" | tr '[:lower:]' '[:upper:]')
[[ "$expected" =~ ^[0-9A-F]{64}$ ]] ||
  die "UPLOAD_CERT_SHA256 no es una huella SHA-256 (64 dígitos hexadecimales). Ver docs/publicacion.md."

# Without -strict jarsigner exits with 0 even for an unsigned file, so its output decides.
verification=$(jarsigner "${ENGLISH[@]}" -verify "$bundle" 2>&1) ||
  die "La firma de $bundle no es válida: $verification"
grep -q 'jar verified' <<<"$verification" || die "$bundle no está firmado."
if grep -q 'unsigned entries' <<<"$verification"; then
  die "$bundle tiene entradas que no cubre la firma."
fi

certificates=$(keytool "${ENGLISH[@]}" -printcert -jarfile "$bundle") ||
  die "No se pudo leer el certificado de $bundle."
fingerprints=$(sed -n 's/^[[:space:]]*SHA256:[[:space:]]*//p' <<<"$certificates" | tr -d ':\r')
# The upload key is self-signed: one signer with one certificate.
[[ "$fingerprints" =~ ^[0-9A-F]{64}$ ]] ||
  die "Se esperaba un solo certificado en $bundle y hay $(grep -c . <<<"$fingerprints" || true)."

[[ "$fingerprints" == "$expected" ]] ||
  die "$bundle está firmado con otro certificado. Esperado: $expected. Encontrado: $fingerprints."

echo "Firma correcta: $bundle, certificado $fingerprints."
