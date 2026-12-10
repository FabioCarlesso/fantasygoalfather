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
# Memória da JVM (#47): limites explícitos para o RSS ficar em ~512 MB em vez de crescer até o
# limite da réplica (o Railway cobra a RAM usada). SerialGC devolve memória ao SO mais fácil que o G1;
# ExitOnOutOfMemoryError derruba o processo e o Restart Policy sobe de novo. Sobrescreva tudo pela
# variável JAVA_OPTS no Railway, sem novo build (ver docs/OPERACAO.md, seção 8).
ENV JAVA_OPTS="-Xms64m -Xmx256m -XX:+UseSerialGC -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=64m -Xss512k -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
