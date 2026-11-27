# syntax=docker/dockerfile:1
# Alvos: build (Maven + JDK 21, compilação e testes; usado pelo serviço `test`)
#        e prod (só o JRE 21 e o jar, usuário não-root).

FROM maven:3.9-eclipse-temurin-21 AS build
# O usuário 1000 roda os testes no compose; o ~/.m2 dele vira um volume nomeado (cache do Maven).
RUN mkdir -p /home/maven/.m2 /app && chown -R 1000:1000 /home/maven /app
ENV HOME=/home/maven MAVEN_CONFIG=/home/maven/.m2
WORKDIR /app
USER 1000:1000
COPY --chown=1000:1000 .mvn .mvn
COPY --chown=1000:1000 mvnw pom.xml ./
RUN --mount=type=cache,target=/home/maven/.m2,uid=1000,gid=1000 ./mvnw -B -q dependency:go-offline
COPY --chown=1000:1000 config config
COPY --chown=1000:1000 src src
RUN --mount=type=cache,target=/home/maven/.m2,uid=1000,gid=1000 \
    ./mvnw -B -q package -Dmaven.test.skip=true -Djacoco.skip=true -Dspotless.check.skip=true -Dcheckstyle.skip=true

FROM eclipse-temurin:21-jre AS prod
RUN groupadd --system goomer && useradd --system --gid goomer --home /app goomer
WORKDIR /app
COPY --from=build --chown=goomer:goomer /app/target/goomer-menu.jar app.jar
USER goomer
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
