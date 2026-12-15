FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY api-common/pom.xml ./api-common/pom.xml
COPY api-gateway/pom.xml ./api-gateway/pom.xml
COPY backup-service/pom.xml ./backup-service/pom.xml
COPY booking-service/pom.xml ./booking-service/pom.xml
COPY catalog-service/pom.xml ./catalog-service/pom.xml
COPY common-client/pom.xml ./common-client/pom.xml
COPY events-common/pom.xml ./events-common/pom.xml
COPY identity-service/pom.xml ./identity-service/pom.xml
COPY notification-service/pom.xml ./notification-service/pom.xml
COPY outbox-common/pom.xml ./outbox-common/pom.xml
COPY profile-service/pom.xml ./profile-service/pom.xml
COPY review-service/pom.xml ./review-service/pom.xml
COPY security-common/pom.xml ./security-common/pom.xml
RUN --mount=type=cache,target=/root/.m2 \
    mvn --batch-mode --no-transfer-progress \
    -f pom.xml \
    -pl backup-service \
    -am \
    -DskipTests \
    dependency:go-offline

COPY . .
RUN mvn --batch-mode --no-transfer-progress \
    -f pom.xml \
    -pl backup-service \
    -am \
    -DskipTests \
    package

FROM eclipse-temurin:21-jre AS java-runtime

FROM mysql:26.7

RUN echo '[mysql-community]' > /etc/yum.repos.d/mysql-community.repo \
    && echo 'name=MySQL Community 8.0' >> /etc/yum.repos.d/mysql-community.repo \
    && echo 'baseurl=https://repo.mysql.com/yum/mysql-8.0-community/el/9/$basearch/' >> /etc/yum.repos.d/mysql-community.repo \
    && echo 'enabled=1' >> /etc/yum.repos.d/mysql-community.repo \
    && echo 'gpgcheck=1' >> /etc/yum.repos.d/mysql-community.repo \
    && echo 'gpgkey=file:///etc/pki/rpm-gpg/RPM-GPG-KEY-mysql' >> /etc/yum.repos.d/mysql-community.repo \
    && microdnf remove -y mysql-community-server-minimal \
    && microdnf install -y mysql-community-client \
    && microdnf clean all

COPY --from=java-runtime /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"

WORKDIR /app
RUN mkdir -p /var/lib/backup-worker && chown mysql:mysql /var/lib/backup-worker
COPY --from=build /workspace/backup-service/target/backup-service-0.1.0-SNAPSHOT.jar /app/app.jar
COPY backup-service/docker-entrypoint.sh /usr/local/bin/backup-service-entrypoint
RUN chmod 755 /usr/local/bin/backup-service-entrypoint

EXPOSE 8090
ENTRYPOINT ["bash", "/usr/local/bin/backup-service-entrypoint"]
