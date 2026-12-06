# Build stage: compile and package the jar. Tests run in CI and locally, not in the image build.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# Runtime stage: the jar and a non-root user. No secret enters a layer.
FROM eclipse-temurin:25-jre
ENV LANG=C.UTF-8 LC_ALL=C.UTF-8
RUN useradd --uid 10002 --create-home --shell /usr/sbin/nologin mbve \
    && mkdir -p /var/lib/mbve /opt/mbve \
    && chown mbve /var/lib/mbve
COPY --from=build /build/target/mbve.jar /opt/mbve/mbve.jar
USER mbve
VOLUME /var/lib/mbve
# The exec form sends SIGTERM to the JVM, which then finishes the storyboard run in progress.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "/opt/mbve/mbve.jar"]
CMD ["serve"]
