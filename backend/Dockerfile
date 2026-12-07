FROM maven:3.10.0-eclipse-temurin-27@sha256:a83dca2f65c72ace081f55a63231adbd6d88741caa4fdc68f7d5c9e450d1070c AS build
WORKDIR /app

# Cache de dependências: só re-baixa quando pom.xml muda
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Build do código
COPY src ./src
RUN mvn clean package -DskipTests

# JDK 21 no runtime = o mesmo do build e do CI (deploy.yml); evita rodar em producao uma versao nunca testada.
FROM eclipse-temurin:21-jre-alpine@sha256:b48e02e0ea88d7bfb305335df94923bdef394905f4147dccd52e873cf17b1088
# apk upgrade: a imagem base ainda nao incorporou patches do Alpine upstream
# para libexpat (CVE-2026-56131/56407/56408), p11-kit/p11-kit-trust
# (CVE-2026-2100), libssl3/libcrypto3 (CVE-2026-14456) e sqlite-libs
# (CVE-2026-11822/11824) e brotli-libs (CVE-2026-111497) — corrigidas aqui em vez de esperar nova build do Temurin.
RUN apk add --no-cache wget && apk upgrade --no-cache libexpat p11-kit p11-kit-trust libssl3 libcrypto3 sqlite-libs brotli-libs && addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build --chown=app:app /app/target/portalcursos-backend.jar app.jar
# Volume nomeado novo montado em /app/uploads herda dono root do diretório
# da imagem; cria e ajusta ownership antes de trocar para o usuário não-root.
RUN mkdir -p /app/uploads && chown -R app:app /app/uploads
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
