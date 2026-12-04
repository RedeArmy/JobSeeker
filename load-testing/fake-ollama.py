#!/usr/bin/env python3
"""Ollama falso para las pruebas de carga: responde `POST /api/embed` con un vector determinista.

Cada texto da siempre el mismo vector unitario de 1024 dimensiones, derivado de su SHA-256. No tiene
semántica (dos textos parecidos no dan vectores parecidos): sirve para que el trabajador real de
`matching` calcule y guarde embeddings sin un modelo, y medir lo que no depende de él. La latencia del
modelo real se mide aparte, en hardware con AVX2 (TD-029).

Uso: python3 load-testing/fake-ollama.py [puerto]   (por defecto 11999)
"""

import hashlib
import json
import math
import struct
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DIMENSIONS = 1024


def vector(text):
    values = []
    counter = 0
    while len(values) < DIMENSIONS:
        digest = hashlib.sha256(f"{counter}:{text}".encode("utf-8")).digest()
        for i in range(0, len(digest), 4):
            values.append(struct.unpack(">i", digest[i : i + 4])[0] / 2**31)
        counter += 1
    values = values[:DIMENSIONS]
    norm = math.sqrt(sum(v * v for v in values)) or 1.0
    return [v / norm for v in values]


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/api/embed":
            self.send_error(404)
            return
        body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", "0"))))
        texts = body.get("input", "")
        texts = texts if isinstance(texts, list) else [texts]
        payload = json.dumps(
            {"model": body.get("model", ""), "embeddings": [vector(t) for t in texts]}
        ).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, *args):
        pass


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 11999
    ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
