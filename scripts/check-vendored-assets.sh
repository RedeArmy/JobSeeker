#!/usr/bin/env bash
# Vigila los archivos de terceros copiados al repositorio (TD-071): Dependabot no ve archivos
# estáticos, así que su versión y origen viven en third-party/vendored-assets.tsv. La huella local ya
# la fija VendoredAssetsTest (con cada PR); este script, que usa red y corre cada semana, comprueba
# que el origen oficial de esa versión sigue siendo el mismo archivo y avisa si hay una versión nueva
# dentro de la misma mayor (una mayor nueva, como htmx 4, exige un ADR: ADR-0005).
#
# Uso: bash scripts/check-vendored-assets.sh
set -euo pipefail
cd "$(dirname "$0")/.."

manifiesto="third-party/vendored-assets.tsv"
fallos=0
mal() { printf 'ERROR: %s\n' "$1" >&2; fallos=$((fallos + 1)); }

while IFS=$'\t' read -r ruta nombre version origen _licencia; do
  case "$ruta" in '' | '#'*) continue ;; esac
  [ -f "$ruta" ] || { mal "$nombre: no existe $ruta"; continue; }
  actual="$(sha256sum "$ruta" | cut -d' ' -f1)"
  oficial="$(curl --fail --silent --show-error --location --retry 3 "$origen" | sha256sum | cut -d' ' -f1)" \
    || { mal "$nombre: no se pudo descargar $origen"; continue; }
  [ "$oficial" = "$actual" ] || mal "$nombre $version: la copia de $ruta ya no es el archivo oficial de esa versión"

  # Solo htmx tiene origen en GitHub hoy; otro activo agregaría su repositorio al manifiesto.
  if [ "$nombre" = "htmx" ]; then
    mayor="${version%%.*}"
    ultima="$(curl --fail --silent --show-error --retry 3 \
      "https://api.github.com/repos/bigskysoftware/htmx/releases?per_page=50" |
      python3 -c "
import json, sys
mayor = sys.argv[1]
def clave(t): return tuple(int(x) for x in t.lstrip('v').split('.'))
tags = [r['tag_name'] for r in json.load(sys.stdin) if r['tag_name'].startswith('v' + mayor + '.') and not r.get('prerelease')]
print(max(tags, key=clave).lstrip('v') if tags else '')" "$mayor")"
    if [ -n "$ultima" ] && [ "$ultima" != "$version" ]; then
      mal "$nombre: hay una versión $ultima dentro de la mayor $mayor y se usa la $version"
    fi
  fi
done < "$manifiesto"

[ "$fallos" -eq 0 ] && echo "Activos de terceros OK." || exit 1
