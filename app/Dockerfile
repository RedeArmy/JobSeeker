# syntax=docker/dockerfile:1
#
# Imagen del único desplegable (ADR-0026, ADR-0014: imagen JVM, sin GraalVM Native en el MVP).
# Construir desde la raíz del repositorio:  docker build -f app/Dockerfile -t jobseeker-app .
#
# Las imágenes base van fijadas por digest: una etiqueta se puede mover y cambiar lo que se despliega
# sin que cambie este archivo. Dependabot propone el digest nuevo (ecosistema `docker`).

# ---- etapa de compilación ----
# Compila con Java 25 LTS, el mismo JDK que la ejecución y el CI (ADR-0014; TD-024: antes usaba la
# imagen de Temurin 26, no LTS). El comprobador de abajo se mantiene como red: exige bytecode de Java
# 25 aunque una actualización de la imagen cambiara el JDK.
FROM maven:3.10.0-eclipse-temurin-26-noble@sha256:69a6c37f0a91fca2c9d0cdd684c9c0ea7b1bc00d4196749c24440b2e02ad163d AS build
WORKDIR /src
COPY . .
# La calidad (formato, PMD, pruebas) ya la valida el CI con `mvn verify`; aquí solo se empaqueta.
# La caché de Maven evita descargar las dependencias en cada construcción.
# Maven Central responde 429 a los ejecutores compartidos del CI cuando se descarga de golpe (el
# límite por IP también tumbó el escaneo de Trivy): por omisión se reintenta 3 veces con esperas de
# 5 s, que no alcanzan. Se piden más reintentos con espera creciente (obedece `Retry-After`); se
# nombran las dos familias de propiedades porque el prefijo depende de la versión del resolvedor.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -q -pl app -am -DskipTests -Dspotless.skip=true -Dpmd.skip=true -Djacoco.skip=true \
        -Daether.connector.http.retryHandler.count=8 -Daether.connector.http.retryHandler.interval=15000 \
        -Daether.transport.http.retryHandler.count=8 -Daether.transport.http.retryHandler.interval=15000 \
        package \
 && (javap -v -cp app/target/classes com.usac.jobseeker.app.JobSeekerApplication | grep -q 'major version: 69' \
     || { echo 'ERROR: el bytecode no es de Java 25 (ADR-0014)' >&2; exit 1; }) \
 && cp app/target/app-*-SNAPSHOT.jar /tmp/app.jar \
 && java -Djarmode=tools -jar /tmp/app.jar extract --layers --launcher --destination /layers

# ---- etapa de ejecución ----
FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd AS runtime
# Fuentes empaquetadas: la generación de PDF (openhtmltopdf) no debe depender de las del anfitrión.
# `libc-bin` se nombra para actualizarlo al parche de seguridad de Ubuntu (CVE-2026-136270, HIGH) que
# la imagen base fijada aún no trae; el escaneo de CI (Trivy) falla con vulnerabilidades corregibles.
# Se puede quitar cuando Dependabot suba el digest a una base que ya lo incluya.
RUN apt-get update \
 && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core libc-bin \
 && rm -rf /var/lib/apt/lists/* \
 && groupadd --system --gid 10001 jobseeker \
 && useradd --system --uid 10001 --gid jobseeker --no-create-home --shell /usr/sbin/nologin jobseeker
WORKDIR /app
# Una capa por tipo de contenido: las dependencias casi no cambian y se reutilizan entre construcciones.
COPY --from=build --chown=10001:10001 /layers/dependencies/ ./
COPY --from=build --chown=10001:10001 /layers/spring-boot-loader/ ./
COPY --from=build --chown=10001:10001 /layers/snapshot-dependencies/ ./
COPY --from=build --chown=10001:10001 /layers/application/ ./
# Usuario sin privilegios (UID numérico, para que Kubernetes y similares puedan verificarlo).
USER 10001:10001
EXPOSE 8080
# TD-079: la sonda vive en la imagen para que cualquier orquestador la herede. No hay curl ni wget a
# propósito (menos superficie de ataque): bash y /dev/tcp bastan. Consulta el puerto de gestión
# (TD-067) por el bucle local, que siempre escucha aunque se cambie `MANAGEMENT_ADDRESS`.
ENV MANAGEMENT_PORT=8081
HEALTHCHECK --interval=10s --timeout=5s --start-period=40s --retries=12 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${MANAGEMENT_PORT} && printf 'GET /actuator/health/readiness HTTP/1.0\\r\\n\\r\\n' >&3 && grep -q '\"status\":\"UP\"' <&3"]
# --enable-native-access evita los avisos de la JVM 24+ (hallazgo 3 del spike R13). El 75 % de la
# memoria del contenedor para el heap deja margen al resto de la JVM.
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
