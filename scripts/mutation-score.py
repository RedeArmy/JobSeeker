#!/usr/bin/env python3
"""Resume el informe de PIT de un módulo (TD-070): mutantes y puntaje de mutación.

Lee `<módulo>/target/pit-reports/mutations.xml` y escribe una línea en Markdown (para el resumen del
trabajo de CI) con los mutantes generados, los muertos y el puntaje. Solo biblioteca estándar.

Uso: python3 -I scripts/mutation-score.py <módulo> [umbral-%]
Con umbral, sale con error si el puntaje es menor (0 o sin argumento: solo informa).
"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def main() -> int:
    modulo = sys.argv[1]
    umbral = float(sys.argv[2]) if len(sys.argv) > 2 else 0.0
    informe = Path(modulo) / "target" / "pit-reports" / "mutations.xml"
    if not informe.is_file():
        print(f"| {modulo} | sin informe | - | - |")
        return 1
    estados = [m.get("status") for m in ET.parse(informe).getroot().iter("mutation")]
    # Sin cobertura no es un mutante evaluable: el puntaje se mide sobre lo que las pruebas alcanzan.
    evaluables = [e for e in estados if e != "NO_COVERAGE"]
    muertos = sum(1 for e in evaluables if e in ("KILLED", "TIMED_OUT", "MEMORY_ERROR"))
    puntaje = 100.0 * muertos / len(evaluables) if evaluables else 100.0
    print(f"| {modulo} | {len(estados)} | {muertos} | {puntaje:.1f} % |")
    if puntaje < umbral:
        print(f"El puntaje de {modulo} ({puntaje:.1f} %) es menor que el umbral ({umbral} %)", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
