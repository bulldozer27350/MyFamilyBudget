# syntax=docker/dockerfile:1

# =============================================================================
# Image finale, legere, sans outils de build.
#
# Le jar executable Spring Boot n'est plus compile ici : il est deja construit
# par le job build-and-test (mvn package, qui embarque aussi la vue frontend
# et execute les tests) et recupere en artefact GitHub Actions par le job
# build-and-push (voir .github/workflows/ci-cd.yml), qui le place dans le
# contexte de ce build au meme chemin que l'ancien stage Maven. Ce Dockerfile
# se limite donc a une image runtime : plus de resolution Maven ni
# d'authentification GitHub Packages necessaire pour construire l'image.
# =============================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN addgroup -S myfamilybudget && adduser -S myfamilybudget -G myfamilybudget

WORKDIR /app

# Utilisation du pattern *.jar pour eviter de hardcoder la version (ex: 1.0.0-SNAPSHOT).
COPY back/bootstrap/target/*.jar /app/app.jar

RUN chown -R myfamilybudget:myfamilybudget /app
USER myfamilybudget

ENV SPRING_PROFILES_ACTIVE=docker

EXPOSE 8080

# /myfamilybudget/index.html ne verifie que la servlet statique, pas l'etat reel de l'application
# (connexion a la base notamment). /actuator/health (Spring Boot Actuator) agrege l'indicateur "db"
# fourni automatiquement des que le starter actuator est present, et reste accessible sans
# authentification (voir SecurityConfig).
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=5 \
    CMD wget -qO- http://localhost:8080/myfamilybudget/actuator/health >/dev/null 2>&1 || exit 1

ENTRYPOINT ["java", "-Xms64m", "-Xmx512m", "-jar", "/app/app.jar"]
