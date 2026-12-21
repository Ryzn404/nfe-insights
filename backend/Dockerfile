# syntax=docker/dockerfile:1

# Etapa 1: gera o jar com o Maven Wrapper. Os testes rodam no CI, não aqui.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 \
    chmod +x mvnw \
    && ./mvnw -B -q -DskipTests package \
    && cp target/nfe-insights-*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# Etapa 2: só a JRE e as camadas do jar (dependências mudam menos que o código),
# rodando com um usuário sem privilégios.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app --no-create-home app
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
USER app
ENV SPRING_PROFILES_ACTIVE=prod
# Por padrão a JVM usa só 25% da memória do contêiner. Com 60% ainda sobra espaço para metaspace e threads em 512 MB.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "application.jar"]
