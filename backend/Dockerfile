# Imagen del backend de Milo para deploy (Render, Koyeb, etc.).
#
# Construir desde backend/:   docker build -t milo-backend .
# Ejecutar (ejemplo local):   docker run -p 8080:8080 --env-file ../.env milo-backend
#
# Los tests NO corren acá (-DskipTests): los de integración usan Testcontainers y necesitan
# Docker, que no existe dentro del build. El gate sigue siendo `mvn clean test` antes de mergear.
#
# Variables de entorno: SPRING_PROFILES_ACTIVE (dev = con datos y cuentas demo, prod = sin seed),
# DB_URL, DB_USER, DB_PASSWORD, JWT_SECRET, CORS_ALLOWED_ORIGINS. Ver application.yml.

# ---------- Etapa 1: compilación ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Dependencias primero: esta capa queda en caché mientras no cambie el pom.xml.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q package -DskipTests \
    && cp target/milo-backend-*.jar app.jar

# ---------- Etapa 2: ejecución (solo JRE) ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Usuario sin privilegios.
RUN addgroup -S milo && adduser -S milo -G milo
USER milo

COPY --from=build /app/app.jar app.jar

# MaxRAMPercentage: los planes gratuitos tienen ~512 MB; la JVM usa hasta el 75 % para el heap.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1"

EXPOSE 8080

# Render (y otros) inyectan el puerto en $PORT; la app lee SERVER_PORT. Sin $PORT, usa 8080.
ENTRYPOINT ["sh", "-c", "export SERVER_PORT=\"${PORT:-${SERVER_PORT:-8080}}\"; exec java $JAVA_OPTS -jar app.jar"]
