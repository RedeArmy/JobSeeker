# Pruebas de carga

Instrumento para medir los requisitos de rendimiento y escala (NFR-PERF-01, 02 y 04; NFR-SCAL-01 y 02)
con k6. La decisión, el procedimiento completo y los resultados con su fecha y su máquina están en
[`docs/05-engineering/load-testing.md`](../docs/05-engineering/load-testing.md).

| Archivo | Qué hace |
|---|---|
| `seed.sql` | Siembra en una base **desechable** el volumen de NFR-SCAL-02 y un pipeline de 200 postulaciones |
| `seed-pipeline-scores.sql` | Agrega los puntajes de esas postulaciones, tomando la forma de un desglose real |
| `fake-ollama.py` | Ollama falso y determinista para que el trabajador real calcule los embeddings sin modelo |
| `login.sh` | Inicia sesión por Clavaris e imprime la cookie de sesión |
| `k6/browse.js` | Escenarios: candidatos buscan, abren una vacante y ven su puntaje; reclutadores ven el pipeline y los sugeridos |
| `run.sh` | Ejecuta k6 en Docker (imagen fijada) y guarda la salida en `results/` |

Nunca contra una base con datos reales: `seed.sql` inserta miles de cuentas de prueba.
