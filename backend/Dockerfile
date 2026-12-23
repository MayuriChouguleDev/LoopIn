FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
COPY ${MODULE}/pom.xml .
COPY ${MODULE}/src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package
FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl
COPY --from=build /src/target/*.jar /app.jar
USER 10001
ENTRYPOINT ["java","-Xmx256m","-jar","/app.jar"]