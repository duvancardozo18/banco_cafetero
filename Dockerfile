FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY transferencias-service/pom.xml transferencias-service/
COPY rii-simulator/pom.xml rii-simulator/
COPY transferencias-service/src transferencias-service/src
COPY rii-simulator/src rii-simulator/src
ARG MODULO
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${MODULO} -am package -DskipTests

FROM eclipse-temurin:21-jre
ARG MODULO
WORKDIR /app
COPY --from=build /src/${MODULO}/target/${MODULO}-1.0.0-SNAPSHOT.jar app.jar
RUN useradd --system --no-create-home app
USER app
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
