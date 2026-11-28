
# ---------- stage 1 : build ----------
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .

# Cache Maven dependencies
RUN mvn -B -q dependency:go-offline || true

COPY src ./src

RUN mvn -B -q clean package -DskipTests

# ---------- stage 2 : runtime ----------
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

RUN addgroup -S app && adduser -S app -G app

COPY --from=build /app/target/*.jar app.jar

USER app

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
