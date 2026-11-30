#!/usr/bin/env bash
# La Secret Key de borrado de JobSeeker en el Clavaris de un entorno (BR-DATA-06, ADR-0013;
# docs/03-architecture/tdd/account-lifecycle.md §10).
#
#   create <archivo>              crea la clave, solo con `platform:accounts:delete`, y la escribe
#                                 en <archivo> (permisos 600); se niega si ya hay una activa
#   verify                        comprueba la clave configurada SIN borrar nada
#   rotate <client_id> <archivo>  secreto nuevo para esa clave (el anterior deja de valer)
#   revoke <client_id>            desactiva la clave
#
# Todo por variables de entorno, nunca por argumentos: un argumento se ve en la lista de procesos.
#   CLAVARIS_ADMIN_BASE_URL       raíz de Clavaris, sin /o/{id} (https; http solo en localhost)
#   CLAVARIS_ORGANIZATION_ID      la organización de JobSeeker en ese Clavaris
#   create/rotate/revoke: CLAVARIS_PLATFORM_CLIENT_ID y CLAVARIS_PLATFORM_CLIENT_SECRET. Es la
#     credencial de plataforma, que alcanza TODAS las organizaciones: la tiene el operador de
#     Clavaris, se exporta solo para esta ejecución y JobSeeker nunca la guarda.
#   verify: CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID y CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET.
#
# Ningún secreto ni token se imprime.
set -euo pipefail
umask 077

readonly SCOPE="platform:accounts:delete"

die() { echo "ERROR: $*" >&2; exit 1; }
uso() { sed -n '2,20p' "$0" | sed 's/^# \{0,1\}//' >&2; exit 2; }

need() {
  for nombre in "$@"; do
    [ -n "${!nombre:-}" ] || die "falta la variable $nombre"
    case "${!nombre}" in *'"'* | *$'\n'* | *'\'*) die "$nombre tiene caracteres no admitidos" ;; esac
  done
}

base() {
  need CLAVARIS_ADMIN_BASE_URL CLAVARIS_ORGANIZATION_ID
  case "$CLAVARIS_ADMIN_BASE_URL" in
    https://* | http://localhost* | http://127.0.0.1*) ;;
    *) die "CLAVARIS_ADMIN_BASE_URL debe ser https (http solo en localhost)" ;;
  esac
  [[ "$CLAVARIS_ORGANIZATION_ID" =~ ^[0-9a-fA-F-]{36}$ ]] || die "CLAVARIS_ORGANIZATION_ID no es un UUID"
  BASE="${CLAVARIS_ADMIN_BASE_URL%/}"
}

# Lee un campo de un JSON de la entrada estándar; vacío si no está.
campo() { python3 -I -c 'import json,sys
try: d=json.load(sys.stdin)
except Exception: sys.exit(0)
v=d.get(sys.argv[1]) if isinstance(d,dict) else None
print(v if v is not None else "")' "$1"; }

# peticion <MÉTODO> <ruta> <línea de configuración de curl con la credencial> [args de curl]
# La credencial entra por la entrada estándar de curl (-K -). Deja el cuerpo en CUERPO y el código
# en CODIGO.
peticion() {
  local metodo="$1" ruta="$2" credencial="$3" salida
  shift 3
  salida=$(printf '%s\n' "$credencial" |
    curl -sS --max-time 20 -K - -X "$metodo" -w '\n%{http_code}' "$@" "$BASE$ruta") ||
    die "no se pudo conectar con Clavaris en $BASE"
  CODIGO="${salida##*$'\n'}"
  CUERPO="${salida%$'\n'*}"
}

token_de_plataforma() {
  need CLAVARIS_PLATFORM_CLIENT_ID CLAVARIS_PLATFORM_CLIENT_SECRET
  peticion POST /oauth2/token "user = \"$CLAVARIS_PLATFORM_CLIENT_ID:$CLAVARIS_PLATFORM_CLIENT_SECRET\"" \
    -d grant_type=client_credentials --data-urlencode "scope=$1"
  [ "$CODIGO" = 200 ] || die "Clavaris rechazó la credencial de plataforma (HTTP $CODIGO)"
  TOKEN=$(printf '%s' "$CUERPO" | campo access_token)
  [ -n "$TOKEN" ] || die "la respuesta no trae token"
}

# Los client_id de las claves activas de la organización que ya pueden borrar cuentas.
claves_de_borrado_activas() {
  peticion GET "/api/v1/admin/organizations/$CLAVARIS_ORGANIZATION_ID/secret-keys" \
    "header = \"Authorization: Bearer $TOKEN\""
  [ "$CODIGO" = 200 ] || die "no se pudieron listar las claves de la organización (HTTP $CODIGO)"
  printf '%s' "$CUERPO" | python3 -I -c 'import json,sys
for k in json.load(sys.stdin):
    if k.get("active") and sys.argv[1] in k.get("allowedScopes", []):
        print(k["clientId"])' "$SCOPE"
}

# Escribe las tres variables que usa la aplicación, sin pasar el secreto por la salida.
escribir() {
  local archivo="$1" id="$2" secreto="$3"
  printf 'CLAVARIS_ADMIN_BASE_URL=%s\nCLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID=%s\nCLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET=%s\n' \
    "$BASE" "$id" "$secreto" >"$archivo"
  echo "Clave $id escrita en $archivo (solo lectura para ti)."
  echo "Cárgala en el gestor de secretos del entorno, compruébala con «verify» y borra el archivo."
}

comprobar_destino() {
  [ -n "${1:-}" ] || uso
  [ ! -e "$1" ] || die "$1 ya existe: no se sobrescribe un archivo de secretos"
}

crear() {
  comprobar_destino "${1:-}"
  base
  token_de_plataforma "platform:secret-keys:write"
  local activas
  activas=$(claves_de_borrado_activas)
  [ -z "$activas" ] ||
    die "ya hay una clave de borrado activa ($(echo "$activas" | tr '\n' ' ')): usa «rotate» o revócala antes"
  peticion POST "/api/v1/admin/organizations/$CLAVARIS_ORGANIZATION_ID/secret-keys" \
    "header = \"Authorization: Bearer $TOKEN\"" \
    -H 'Content-Type: application/json' -d "{\"allowedScopes\":[\"$SCOPE\"]}"
  [ "$CODIGO" = 201 ] || die "Clavaris no creó la clave (HTTP $CODIGO)"
  escribir "$1" "$(printf '%s' "$CUERPO" | campo clientId)" "$(printf '%s' "$CUERPO" | campo clientSecret)"
}

rotar() {
  [ -n "${1:-}" ] || uso
  comprobar_destino "${2:-}"
  base
  token_de_plataforma "platform:secret-keys:rotate"
  peticion POST "/api/v1/admin/organization-clients/$1/rotate-secret" \
    "header = \"Authorization: Bearer $TOKEN\""
  [ "$CODIGO" = 200 ] || die "Clavaris no rotó la clave (HTTP $CODIGO)"
  escribir "$2" "$1" "$(printf '%s' "$CUERPO" | campo clientSecret)"
}

revocar() {
  [ -n "${1:-}" ] || uso
  base
  token_de_plataforma "platform:secret-keys:rotate"
  peticion POST "/api/v1/admin/organization-clients/$1/revoke" "header = \"Authorization: Bearer $TOKEN\""
  case "$CODIGO" in 2??) echo "Clave $1 revocada." ;; *) die "Clavaris no revocó la clave (HTTP $CODIGO)" ;; esac
}

# Sin efectos: pide un token, mira lo que dice y pide borrar un identificador que no existe.
verificar() {
  base
  need CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET
  local credencial="user = \"$CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID:$CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET\""

  peticion POST /oauth2/token "$credencial" -d grant_type=client_credentials --data-urlencode "scope=$SCOPE"
  [ "$CODIGO" = 200 ] || die "la clave no da token (HTTP $CODIGO): secreto mal copiado o clave revocada"
  TOKEN=$(printf '%s' "$CUERPO" | campo access_token)
  echo "OK  la clave da token"

  # El payload del JWT: de qué organización es y qué alcances trae.
  printf '%s' "$TOKEN" | python3 -I -c 'import base64,json,sys
p=sys.stdin.read().split(".")[1]
c=json.loads(base64.urlsafe_b64decode(p+"="*(-len(p)%4)))
scope=c.get("scope", [])
scope=scope.split() if isinstance(scope,str) else scope
if str(c.get("organization_id")).lower()!=sys.argv[1].lower():
    sys.exit("ERROR: la clave no es de la organización indicada (o es una credencial de plataforma)")
if sorted(scope)!=[sys.argv[2]]:
    sys.exit("ERROR: el token trae otros alcances: %s" % " ".join(scope))' \
    "$CLAVARIS_ORGANIZATION_ID" "$SCOPE"
  echo "OK  es de la organización indicada y solo puede borrar cuentas"

  peticion POST /oauth2/token "$credencial" -d grant_type=client_credentials \
    --data-urlencode "scope=platform:organizations:write"
  [ "$CODIGO" != 200 ] || die "la clave también obtiene otros alcances: tiene más permisos de los necesarios"
  echo "OK  no obtiene otros alcances"

  local inexistente
  inexistente=$(python3 -I -c 'import uuid; print(uuid.uuid4())')
  peticion POST "/api/v1/admin/accounts/$inexistente:delete" "header = \"Authorization: Bearer $TOKEN\""
  # Clavaris responde 403 a un id que no es de la organización, exista o no (ADR-0047 de Clavaris).
  [ "$CODIGO" = 403 ] || die "pedir borrar una cuenta inexistente respondió HTTP $CODIGO y se esperaba 403"
  echo "OK  la API de borrado responde y no actúa sobre una cuenta ajena"
  echo "La clave de este entorno está lista."
}

case "${1:-}" in
  create) shift; crear "$@" ;;
  verify) verificar ;;
  rotate) shift; rotar "$@" ;;
  revoke) shift; revocar "$@" ;;
  *) uso ;;
esac
