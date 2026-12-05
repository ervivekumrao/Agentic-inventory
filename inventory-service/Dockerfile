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
WORKDIR /app
ARG JAR_FILE=build/libs/*.jar
ARG BUILD_JWT_SECRET=build-time-training-secret-key-64-bytes-min-length-0123456789abcdef

COPY ${JAR_FILE} /tmp/libs/
COPY entrypoint.sh /app/entrypoint.sh

RUN JAR_PATH=$(ls /tmp/libs/*.jar | grep -v -- '-plain\.jar$' | head -n 1) && \
    test -n "${JAR_PATH}" && cp "${JAR_PATH}" /app/app.jar && rm -rf /tmp/libs && \
    java -Djarmode=tools -jar app.jar extract --destination /app/extracted && \
    mkdir -p /app/cds && \
    java -XX:ArchiveClassesAtExit=/app/cds/app.jsa \
         -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 \
         -Dapp.jwt.secret=${BUILD_JWT_SECRET} \
         -Dforecasting.api.key=build-forecasting-api-key-32-chars-long \
         -Dspring.context.exit=onRefresh \
         -Dspring.flyway.enabled=false \
         -Dspring.sql.init.mode=never \
         -Dspring.datasource.url="jdbc:h2:mem:cds_training;DB_CLOSE_DELAY=-1" \
         -Dspring.datasource.driver-class-name="org.h2.Driver" \
         -Dspring.jpa.database-platform="org.hibernate.dialect.H2Dialect" \
         -Dspring.jpa.hibernate.ddl-auto="create-drop" \
         -Dspring.kafka.bootstrap-servers="localhost:9092" \
         -jar app.jar && \
    test -s /app/cds/app.jsa

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get upgrade -y && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN groupadd -r appgroup && useradd -r -u 10001 -g appgroup appuser
WORKDIR /app

COPY --from=builder /app/extracted /app/extracted
COPY --from=builder /app/app.jar /app/app.jar
COPY --from=builder /app/cds/app.jsa /app/cds/app.jsa
COPY --from=builder /app/entrypoint.sh /app/entrypoint.sh

RUN mkdir -p /app/drivers && \
    chmod +x /app/entrypoint.sh && \
    chown -R root:root /app && \
    chmod -R 555 /app && \
    chmod 444 /app/cds/app.jsa

USER 10001
EXPOSE 8081

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=10 \
  CMD curl -f http://127.0.0.1:8081/actuator/health || exit 1

ENTRYPOINT ["/app/entrypoint.sh"]
