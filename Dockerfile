# --- Stage 1: Build with JDK 25 ---
FROM eclipse-temurin:25-jdk AS builder
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

COPY src/ src/
RUN ./mvnw clean package -DskipTests -B

# --- Stage 2: OpenShift-ready Runtime (JDK 25) ---
FROM eclipse-temurin:25-jdk
WORKDIR /app

COPY --from=builder /workspace/target/openshift-debugging.jar /app/app.jar

# OpenShift runs containers with an arbitrary non-root UID in root group (GID 0)
RUN chgrp -R 0 /app && chmod -R g=u /app
USER 1001

# 8080 = Spring Boot HTTP port, 5005 = JDWP Remote Debug port
EXPOSE 8080 5005

# JAVA_TOOL_OPTIONS is picked up automatically by the JVM, allowing you to enable/disable
# JDWP remote debugging in OpenShift via environment variables without rebuilding the image.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
