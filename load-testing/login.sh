#!/usr/bin/env bash
# Inicia sesión en JobSeeker por el login alojado de Clavaris y escribe la cookie de sesión
# (docs/05-engineering/load-testing.md). Solo para un entorno de prueba: la contraseña llega por la
# variable LOAD_TEST_PASSWORD, nunca como argumento, para que no quede en el historial.
#
# Uso: LOAD_TEST_PASSWORD=... load-testing/login.sh correo@ejemplo [URL de JobSeeker]
set -euo pipefail

email="${1:?falta el correo de la cuenta}"
base="${2:-http://localhost:8080}"
: "${LOAD_TEST_PASSWORD:?define LOAD_TEST_PASSWORD con la contraseña de la cuenta de prueba}"

jar="$(mktemp)"
page="$(mktemp)"
trap 'rm -f "$jar" "$page"' EXIT

# El primer salto lleva al formulario de Clavaris; su acción puede ser relativa a Clavaris.
login_url="$(curl -sS -c "$jar" -b "$jar" -L -o "$page" -w '%{url_effective}' \
  "$base/oauth2/authorization/clavaris")"
csrf="$(sed -n 's/.*name="_csrf" value="\([^"]*\)".*/\1/p' "$page" | head -1)"
# Clavaris deja la acción vacía (envía a la misma URL): sin coincidencia, grep no debe cortar el script.
action="$({ grep -oE '<form[^>]*action="[^"]+"' "$page" || true; } | head -1 \
  | sed 's/.*action="//; s/"$//; s/&amp;/\&/g')"
clavaris_origin="$(printf '%s' "$login_url" | sed -E 's#^(https?://[^/]+).*#\1#')"
case "$action" in
  "") action="$login_url" ;;
  http*) ;;
  *) action="$clavaris_origin$action" ;;
esac

final="$(curl -sS -c "$jar" -b "$jar" -L -o /dev/null -w '%{url_effective}' \
  --data-urlencode "_csrf=$csrf" --data-urlencode "email=$email" \
  --data-urlencode "password=$LOAD_TEST_PASSWORD" "$action")"
case "$final" in
  "$base"/app/*) ;;
  *) echo "el inicio de sesión no terminó en JobSeeker" >&2; exit 1 ;;
esac

session="$(awk '$6 == "SESSION" { print $7 }' "$jar" | tail -1)"
[ -n "$session" ] || { echo "no se obtuvo la cookie SESSION" >&2; exit 1; }
printf '%s\n' "$session"
