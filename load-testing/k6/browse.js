// Escenarios de carga de JobSeeker (docs/05-engineering/load-testing.md). Navegan la web como lo
// hace una persona, con su sesión, y comparan con los objetivos de los requisitos no funcionales:
// NFR-PERF-01 (puntaje), NFR-PERF-02 (pipeline de 200), NFR-PERF-04 (sugeridos sobre NFR-SCAL-02) y
// NFR-SCAL-01 (hasta 100 personas a la vez sin degradación perceptible).
import http from "k6/http";
import { check, sleep } from "k6";

const BASE = __ENV.BASE_URL || "http://localhost:8080";
const JOBS = open("../results/jobs.txt").split("\n").filter((l) => l.trim().length > 0);
const TERMS = ["java", "backend", "datos", "frontend", "devops", "sistemas", "pyhton", "spring"];
const HOLD = __ENV.HOLD || "3m";

export const options = {
  scenarios: {
    candidatos: {
      executor: "ramping-vus",
      exec: "candidate",
      startVUs: 0,
      stages: [
        { duration: "1m", target: Number(__ENV.PEAK_CANDIDATES || 80) },
        { duration: HOLD, target: Number(__ENV.PEAK_CANDIDATES || 80) },
        { duration: "30s", target: 0 },
      ],
    },
    reclutadores: {
      executor: "ramping-vus",
      exec: "recruiter",
      startVUs: 0,
      stages: [
        { duration: "1m", target: Number(__ENV.RECRUITERS || 20) },
        { duration: HOLD, target: Number(__ENV.RECRUITERS || 20) },
        { duration: "30s", target: 0 },
      ],
    },
  },
  // Los objetivos de los requisitos; la búsqueda y la ficha no tienen uno propio y se les pide lo
  // mismo que al puntaje, «sin degradación perceptible».
  thresholds: {
    "http_req_duration{name:busqueda}": ["p(95)<2000"],
    "http_req_duration{name:ficha}": ["p(95)<2000"],
    "http_req_duration{name:puntaje}": ["p(95)<2000"],
    "http_req_duration{name:pipeline}": ["p(95)<3000"],
    "http_req_duration{name:sugeridos}": ["p(95)<3000"],
    http_req_failed: ["rate<0.01"],
    checks: ["rate>0.99"],
  },
};

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

// Sin seguir redirecciones: una sesión vencida volvería a la portada y no debe contar como éxito.
function get(path, session, name, extraHeaders) {
  const res = http.get(`${BASE}${path}`, {
    headers: Object.assign({ Cookie: `SESSION=${session}` }, extraHeaders || {}),
    redirects: 0,
    tags: { name },
  });
  check(res, { [`${name}: 200`]: (r) => r.status === 200 });
  return res;
}

export function candidate() {
  const session = __ENV.CANDIDATE_SESSION;
  get(`/app/jobs?q=${pick(TERMS)}`, session, "busqueda");
  sleep(1 + Math.random() * 2);
  const job = pick(JOBS);
  get(`/app/jobs/${job}`, session, "ficha");
  // La ficha pide el puntaje como fragmento de HTMX: así lo hace el navegador.
  get(`/app/jobs/${job}/score`, session, "puntaje", { "HX-Request": "true" });
  sleep(2 + Math.random() * 3);
}

export function recruiter() {
  const session = __ENV.RECRUITER_SESSION;
  get(`/app/jobs/${__ENV.PIPELINE_JOB}/pipeline`, session, "pipeline");
  sleep(1 + Math.random() * 2);
  get(`/app/jobs/${__ENV.PIPELINE_JOB}/suggestions`, session, "sugeridos");
  sleep(3 + Math.random() * 3);
}
