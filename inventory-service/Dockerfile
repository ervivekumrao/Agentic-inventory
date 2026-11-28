# Copyright (c) 2026 Vivek Umrao.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

FROM eclipse-temurin:21-jre-jammy AS builder
WORKDIR /builder
ARG JAR_FILE=build/libs/*.jar
COPY ${JAR_FILE} app.jar
RUN mkdir -p /builder/cds && \
    java -XX:ArchiveClassesAtExit=/builder/cds/app.jsa \
         -Dspring.context.exit=onRefresh \
         -Dspring.flyway.enabled=false \
         -Dapp.jwt.secret=SmartInventoryDevJwtSecretKeyWithMinimum256BitsLength123456 \
         -Dspring.kafka.bootstrap-servers=localhost:9092 \
         -jar app.jar || true

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN groupadd -r appgroup && useradd -r -u 10001 -g appgroup appuser
WORKDIR /app

COPY --from=builder /builder/app.jar /app/app.jar
COPY --from=builder /builder/cds/app.jsa /app/cds/app.jsa

RUN chown -R appuser:appgroup /app
USER 10001
EXPOSE 8081

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=10 \
  CMD curl -f http://localhost:8081/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:InitialRAMPercentage=50.0", "-XX:SharedArchiveFile=/app/cds/app.jsa", "-Xshare:auto", "-jar", "/app/app.jar"]
