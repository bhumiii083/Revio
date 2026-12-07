# One Dockerfile for every service:  docker build --build-arg MODULE=revio-auth-service -t revio-auth .
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
ARG MODULE
# -am also builds revio-common, which every service depends on
RUN mvn -B -q -pl ${MODULE} -am -DskipTests package

FROM eclipse-temurin:17-jre
ARG MODULE
RUN useradd --system --create-home --uid 1001 revio
WORKDIR /app
COPY --from=build /src/${MODULE}/target/${MODULE}-*.jar /app/app.jar
RUN mkdir -p /app/data && chown -R revio:revio /app
USER revio
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
