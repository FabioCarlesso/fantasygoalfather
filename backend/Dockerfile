# syntax=docker/dockerfile:1
# Build: imagem com JDK + Maven Wrapper. Execução: só JRE, usuário sem privilégios.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
# Sem --mount=type=cache: o Railway exige um id ligado ao serviço. A camada do go-offline já guarda as dependências.
RUN ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B package -DskipTests && cp target/*.jar app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 app
COPY --from=build /app/app.jar app.jar
USER app
# O Railway injeta PORT; localmente o padrão é 8080 (server.port=${PORT:8080}).
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
