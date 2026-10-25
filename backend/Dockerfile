# Use Maven to build the app
FROM maven:3.9.11-eclipse-temurin-25 AS builder

WORKDIR /app
COPY . .
RUN mvn -B clean package -DskipTests

# Use compatible JDK base image (not alpine)
FROM eclipse-temurin:25-jre

WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
