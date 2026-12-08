#!/usr/bin/env bash
# Importa una versión de ESCO en la taxonomía de habilidades (ADR-0019, control D2;
# tdd/cv-module.md §10.9). Arranca el jar con el perfil `taxonomy-import`, sin tareas planificadas y
# sin tráfico: importa en una transacción, registra versión y hashes, y sale. Repetirlo con los
# mismos archivos no cambia nada. El servidor re-enlaza lo guardado al consumir el evento.
#
# Uso: bash scripts/import-esco.sh <versión> <zip> [<zip>...] [-- <jar>]
#   ej.: bash scripts/import-esco.sh v1.2.1 \
#          "$HOME/esco/ESCO dataset - v1.2.1 - classification - es - csv.zip" \
#          "$HOME/esco/ESCO dataset - v1.2.1 - classification - en - csv.zip"
# Toma la conexión a la base del entorno (en desarrollo: set -a; . ./.env; set +a) y conserva los
# perfiles de SPRING_PROFILES_ACTIVE.
set -euo pipefail

if [[ $# -lt 2 ]]; then sed -n '2,12p' "$0"; exit 2; fi
version="$1"; shift
archivos=(); jar=""
while [[ $# -gt 0 ]]; do
  if [[ "$1" == "--" ]]; then jar="${2:-}"; break; fi
  [[ -f "$1" ]] || { echo "ERROR: no existe el archivo: $1" >&2; exit 2; }
  # Los nombres de ESCO llevan espacios pero no comas; la coma separa la lista para Spring.
  [[ "$1" != *,* ]] || { echo "ERROR: el nombre no puede tener comas: $1" >&2; exit 2; }
  archivos+=("$(realpath "$1")"); shift
done
cd "$(dirname "$0")/.."
jar="${jar:-$(ls app/target/app-*.jar 2>/dev/null | grep -v original | head -1)}"
[[ -n "$jar" && -f "$jar" ]] || { echo "ERROR: falta el jar; compílalo con mvn -pl app -am package" >&2; exit 2; }

lista="$(IFS=,; echo "${archivos[*]}")"
exec java --enable-native-access=ALL-UNNAMED -jar "$jar" \
  "--spring.profiles.active=${SPRING_PROFILES_ACTIVE:+${SPRING_PROFILES_ACTIVE},}taxonomy-import" \
  "--jobseeker.cv.taxonomy.import.version=${version}" \
  "--jobseeker.cv.taxonomy.import.files=${lista}"
