# Build stage: compile and package the jar. Tests run in CI and locally, not in the image build.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# Renderer stage: the Node program and its one dependency, installed from the lock file.
FROM node:22-bookworm-slim AS renderer
WORKDIR /renderer
COPY renderer/package.json renderer/package-lock.json ./
RUN npm ci --omit=dev --no-audit --no-fund
COPY renderer/render.mjs ./

# Runtime stage: the JRE, Node, ffmpeg and the Chromium headless shell of Playwright. No secret enters a layer.
FROM eclipse-temurin:25-jre
ENV LANG=C.UTF-8 LC_ALL=C.UTF-8 \
    PLAYWRIGHT_BROWSERS_PATH=/opt/mbve/browsers \
    MBVE_RENDERER_DIR=/opt/mbve/renderer
COPY --from=renderer /usr/local/bin/node /usr/local/bin/node
COPY --from=renderer /renderer /opt/mbve/renderer
RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg \
    && node /opt/mbve/renderer/node_modules/playwright-core/cli.js install --with-deps --only-shell chromium \
    && rm -rf /var/lib/apt/lists/* /root/.cache \
    && useradd --uid 10002 --create-home --shell /usr/sbin/nologin mbve \
    && mkdir -p /var/lib/mbve \
    && chown mbve /var/lib/mbve
COPY --from=build /build/target/mbve.jar /opt/mbve/mbve.jar
USER mbve
VOLUME /var/lib/mbve
# The exec form sends SIGTERM to the JVM, which then finishes the work in progress.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "/opt/mbve/mbve.jar"]
CMD ["serve"]
