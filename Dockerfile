# Backend image. Every setting comes from environment variables (see .env.example); nothing secret is baked in.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
# fonts-liberation / fonts-dejavu: Times New Roman / Arial stand-ins with Vietnamese letters for DOCX -> PDF (PdfFonts)
# postgresql-client-18: pg_dump for System > Backups; must be >= the server version (Neon = PostgreSQL 18), hence PGDG
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl fonts-liberation fonts-dejavu-core \
 && install -d /usr/share/postgresql-common/pgdg \
 && curl -fsSL -o /usr/share/postgresql-common/pgdg/apt.postgresql.org.asc https://www.postgresql.org/media/keys/ACCC4CF8.asc \
 && . /etc/os-release \
 && echo "deb [signed-by=/usr/share/postgresql-common/pgdg/apt.postgresql.org.asc] https://apt.postgresql.org/pub/repos/apt ${VERSION_CODENAME}-pgdg main" > /etc/apt/sources.list.d/pgdg.list \
 && apt-get update \
 && apt-get install -y --no-install-recommends postgresql-client-18 \
 && apt-get purge -y curl && apt-get autoremove -y && rm -rf /var/lib/apt/lists/*
RUN useradd --system --create-home app
WORKDIR /app
# backups are written to /app/backups: mount a volume there or they are lost on every redeploy
RUN mkdir -p /app/backups /app/storage && chown -R app:app /app
COPY --from=build /app/target/KLTN_BE-0.0.1-SNAPSHOT.jar app.jar
USER app
VOLUME ["/app/backups"]
EXPOSE 8080 8081
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "-jar", "app.jar"]
