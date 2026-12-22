# Stage 1: build the React app
FROM node:22 AS client-build
WORKDIR /client
COPY client/package*.json ./
RUN npm ci
COPY client/ ./
RUN npm run build

# Stage 2: build the Spring Boot jar, with the React files inside it
FROM eclipse-temurin:21-jdk AS backend-build
WORKDIR /app
COPY backend/ ./
COPY --from=client-build /client/dist ./src/main/resources/static
RUN chmod +x mvnw && ./mvnw -B -q -DskipTests package

# Stage 3: small runtime image
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend-build /app/target/*.jar app.jar
EXPOSE 8080
# Keep memory low so it fits on a small free server.
CMD ["java", "-XX:MaxRAMPercentage=75", "-XX:+UseSerialGC", "-jar", "app.jar"]