FROM node:22-alpine AS frontend
WORKDIR /ui
COPY frontend/package.json ./
RUN npm install --no-package-lock --no-audit --no-fund
COPY frontend/ .
RUN npm run build
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
COPY --from=frontend /ui/dist/ ./src/main/resources/static/
RUN mvn -B package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/webwatch-0.1.0-SNAPSHOT.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
