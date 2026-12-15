# --- Build ---
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src/ src/
RUN mvn -B -q package -DskipTests && cp target/booking-demo.jar /app.jar

# --- Runtime ---
FROM eclipse-temurin:21-jre
WORKDIR /app
# Sulle piattaforme PaaS il container è sempre dietro il loro proxy HTTPS (profilo prod: X-Forwarded-For).
# Memoria contenuta per il piano gratuito di Render (512 MB).
ENV SPRING_PROFILES_ACTIVE=prod \
    DB_URL="jdbc:h2:file:/app/data/booking" \
    TZ=Europe/Rome \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
RUN groupadd --system app && useradd --system --gid app --no-create-home app \
    && mkdir -p /app/data && chown -R app:app /app/data
COPY --from=build /app.jar /app/booking-demo.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/booking-demo.jar"]
