FROM maven:3.9.11-eclipse-temurin-21@sha256:6fdc855a6ed81d288ca7ca37ac6ff5e9308b612485c0801d70b25a858c83d237 AS build
WORKDIR /app

# Cache de dependências: só re-baixa quando pom.xml muda
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Build do código
COPY src ./src
RUN mvn clean package -DskipTests

# JDK 21 no runtime = o mesmo do build e do CI (deploy.yml); evita rodar em producao uma versao nunca testada.
FROM eclipse-temurin:21-jre-alpine@sha256:b48e02e0ea88d7bfb305335df94923bdef394905f4147dccd52e873cf17b1088
# apk upgrade (todos os pacotes): o digest pinado da imagem base fica para tras do
# repositorio Alpine (busybox/ssl_client, libfontenc, libexpat, libssl3, sqlite-libs...)
# e o Trivy reprova HIGH em pacotes ja corrigidos upstream. Listar pacote a pacote
# quebrava a cada novo CVE; o upgrade total e o mesmo padrao do frontend.
RUN apk add --no-cache wget && apk upgrade --no-cache && addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build --chown=app:app /app/target/portalcursos-backend.jar app.jar
# Volume nomeado novo montado em /app/uploads herda dono root do diretório
# da imagem; cria e ajusta ownership antes de trocar para o usuário não-root.
RUN mkdir -p /app/uploads && chown -R app:app /app/uploads
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
