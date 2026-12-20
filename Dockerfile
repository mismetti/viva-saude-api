# VIVA+ Saúde API — imagem de produção.
# Build: docker build -t viva-saude-api .   (Cloud Run: deploy/cloudrun/deploy.sh)
# Os segredos (DB_PASSWORD, JWT_SECRET, AUDIT_IP_PEPPER...) entram por variável de ambiente
# na hora de rodar, nunca na imagem. Veja docker-compose.prod.yml.

# ---- 1) Build com Maven + JDK 25 ----
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build

# Dependências primeiro: a camada fica em cache enquanto o pom.xml não mudar.
# (Sem RUN --mount: o build funciona em qualquer builder, inclusive o Cloud Build.)
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Os testes usam Testcontainers (precisam de Docker); rode-os no CI, não aqui.
RUN mvn -B -q -DskipTests package \
 && cp target/viva-saude-api-*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# ---- 2) Runtime só com JRE, usuário sem privilégios ----
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

# /data/documents: pasta dos documentos quando DOCUMENTS_STORAGE=local (Docker próprio, com volume).
# No Cloud Run os documentos vão para o bucket.
RUN addgroup -S app && adduser -S -G app -H app \
 && mkdir -p /data/documents && chown app:app /data/documents

# Camadas da menos para a mais alterada (melhor reaproveitamento no pull).
COPY --from=build --chown=app:app /build/extracted/dependencies/ ./
COPY --from=build --chown=app:app /build/extracted/spring-boot-loader/ ./
COPY --from=build --chown=app:app /build/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=app:app /build/extracted/application/ ./

USER app

# Porta: 8080, ou a que a plataforma informar em PORT (Cloud Run). Não defina SERVER_PORT aqui:
# como variável de ambiente ela teria prioridade sobre PORT.
ENV SPRING_PROFILES_ACTIVE=prod \
    TZ=UTC \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- "http://127.0.0.1:${PORT:-8080}/actuator/health" | grep -q '"UP"' || exit 1

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
