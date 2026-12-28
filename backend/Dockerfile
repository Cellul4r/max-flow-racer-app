# syntax=docker/dockerfile:1
# The backend's image. Build it from the repository root, with deploy/docker-compose.yml (docs/deploy.md).

FROM maven:3.10-eclipse-temurin-21-noble AS build
WORKDIR /build
COPY backend/pom.xml ./
COPY backend/src ./src
# The tests need Docker themselves and run in Backend CI, so not here.
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q package -Dmaven.test.skip=true
# The libraries change seldom, so they get a layer of their own: a new version sends only our own classes.
RUN java -Djarmode=tools -jar target/*.jar extract --layers --destination layers --application-filename app.jar

FROM eclipse-temurin:21-jre-noble
RUN useradd --system --no-create-home app
WORKDIR /app
COPY --from=build /build/layers/dependencies/ ./
COPY --from=build /build/layers/spring-boot-loader/ ./
COPY --from=build /build/layers/snapshot-dependencies/ ./
COPY --from=build /build/layers/application/ ./
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
