#!/usr/bin/env bash
# Ejecuta los escenarios de carga con k6 en Docker (docs/05-engineering/load-testing.md). La imagen
# va fijada: el resultado de una versión no se compara con el de otra sin decirlo.
#
# Requiere: JobSeeker en BASE_URL con los datos de seed.sql, y las variables CANDIDATE_SESSION,
# RECRUITER_SESSION y PIPELINE_JOB (lo que imprimen login.sh y seed.sql). JOBS_FILE es un archivo
# con un identificador de vacante por línea.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
: "${CANDIDATE_SESSION:?falta CANDIDATE_SESSION (login.sh)}"
: "${RECRUITER_SESSION:?falta RECRUITER_SESSION (login.sh)}"
: "${PIPELINE_JOB:?falta PIPELINE_JOB (lo imprime seed.sql)}"
jobs_file="${JOBS_FILE:-$here/results/jobs.txt}"
[ -s "$jobs_file" ] || { echo "falta $jobs_file con las vacantes, una por línea" >&2; exit 1; }
cp "$jobs_file" "$here/results/jobs.txt" 2>/dev/null || true
stamp="$(date -u +%Y%m%dT%H%M%SZ)"

# Con el usuario de quien ejecuta: la imagen corre con otro y no podría escribir el resumen.
docker run --rm --network host --user "$(id -u):$(id -g)" \
  -v "$here:/scripts" \
  -e BASE_URL="${BASE_URL:-http://localhost:8080}" \
  -e CANDIDATE_SESSION -e RECRUITER_SESSION -e PIPELINE_JOB \
  -e PEAK_CANDIDATES="${PEAK_CANDIDATES:-80}" -e RECRUITERS="${RECRUITERS:-20}" \
  -e HOLD="${HOLD:-3m}" \
  grafana/k6:1.3.0 run --summary-export "/scripts/results/summary-$stamp.json" \
  /scripts/k6/browse.js | tee "$here/results/k6-$stamp.txt"
