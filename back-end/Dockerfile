FROM maven:3.10.0-eclipse-temurin-27 AS build

WORKDIR /workspace

ARG SERVICE_MODULE
COPY pom.xml ./pom.xml
COPY common/pom.xml ./common/pom.xml
COPY api-gateway/pom.xml ./api-gateway/pom.xml
COPY backup-service/pom.xml ./backup-service/pom.xml
COPY booking-service/pom.xml ./booking-service/pom.xml
COPY catalog-service/pom.xml ./catalog-service/pom.xml
COPY identity-service/pom.xml ./identity-service/pom.xml
COPY notification-service/pom.xml ./notification-service/pom.xml
COPY profile-service/pom.xml ./profile-service/pom.xml
COPY review-service/pom.xml ./review-service/pom.xml
RUN --mount=type=cache,target=/root/.m2 \
    mvn --batch-mode --no-transfer-progress \
    -f pom.xml \
    -pl "${SERVICE_MODULE}" \
    -am \
    -DskipTests \
    dependency:go-offline

COPY . .
RUN mvn --batch-mode --no-transfer-progress \
    -f pom.xml \
    -pl "${SERVICE_MODULE}" \
    -am \
    -DskipTests \
    package

FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S app && adduser -S app -G app
WORKDIR /app

ARG SERVICE_MODULE
COPY --from=build "/workspace/${SERVICE_MODULE}/target/${SERVICE_MODULE}-0.1.0-SNAPSHOT.jar" app.jar

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
