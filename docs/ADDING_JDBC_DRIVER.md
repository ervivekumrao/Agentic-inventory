# Adding a JDBC Driver (MariaDB, Oracle & IBM DB2)

`inventory-service` bundles JDBC drivers for **PostgreSQL**, **MySQL**, **Microsoft SQL Server**, and **H2** (test/dev).

Drivers with restricted redistribution licences or separate test-only packaging—**MariaDB (`mariadb-java-client`, LGPL v2.1)**, **Oracle (`ojdbc11`)**, and **IBM DB2 (`jcc`)**—are **not** packaged inside the distributed `inventory-service` JAR or Docker image.

## Packaging Matrix

| Engine | Gradle scope (`inventory-service`) | Driver artifact | Licence |
| :--- | :--- | :--- | :--- |
| PostgreSQL | `implementation` (bundled) | `org.postgresql:postgresql` | BSD-2-Clause |
| MySQL | `implementation` (bundled) | `com.mysql:mysql-connector-j` | GPL v2 with FOSS exception |
| MariaDB | Not bundled (`integration-tests` Testcontainers only) | `org.mariadb.jdbc:mariadb-java-client` | LGPL v2.1 |
| SQL Server | `implementation` (bundled) | `com.microsoft.sqlserver:mssql-jdbc` | MIT |
| H2 (dev/test only) | `runtimeOnly` | `com.h2database:h2` | MPL 2.0 / EPL 1.0 |
| Oracle | `compileOnly` (BYO) | `com.oracle.database.jdbc:ojdbc11` | Oracle Free Use Terms |
| IBM DB2 | `compileOnly` (BYO) | `com.ibm.db2:jcc` | IBM licence agreement |

> **MariaDB connection note:** To match the CI `Certified Database (mariadb)` suite, mount `mariadb-java-client-*.jar` into `/app/drivers` and use `jdbc:mariadb://<host>:3306/<database>`. Alternatively, you can connect with the bundled `mysql-connector-j` using `jdbc:mysql://<host>:3306/<database>` (leave `INVENTORY_DB_TYPE=AUTO` in either case). See [`DATABASE_SUPPORT.md`](DATABASE_SUPPORT.md#connecting-with-mariadb).

## Option 1: Mount the Driver JAR into the Docker Container (Recommended)

The container image provides `/app/drivers` and [`inventory-service/entrypoint.sh`](../inventory-service/entrypoint.sh) automatically loads any `*.jar` mounted there via Spring Boot `PropertiesLauncher` (`-Dloader.path=/app/drivers`).

### Oracle example

```bash
docker run -d \
  -p 127.0.0.1:8081:8081 \
  -v /path/to/ojdbc11.jar:/app/drivers/ojdbc11.jar:ro \
  -e INVENTORY_DB_TYPE=ORACLE \
  -e SPRING_DATASOURCE_URL=jdbc:oracle:thin:@//db-host:1521/FREEPDB1 \
  -e SPRING_DATASOURCE_USERNAME=inventory \
  -e SPRING_DATASOURCE_PASSWORD=... \
  -e APP_JWT_SECRET=... \
  smart-inventory/inventory-service:latest
```

### IBM DB2 example

```bash
docker run -d \
  -p 127.0.0.1:8081:8081 \
  -v /path/to/jcc.jar:/app/drivers/jcc.jar:ro \
  -e INVENTORY_DB_TYPE=DB2 \
  -e SPRING_DATASOURCE_URL=jdbc:db2://db-host:50000/inventory \
  -e SPRING_DATASOURCE_USERNAME=inventory \
  -e SPRING_DATASOURCE_PASSWORD=... \
  -e APP_JWT_SECRET=... \
  smart-inventory/inventory-service:latest
```

## Option 2: Run the Executable JAR Directly

When running `java -jar` outside Docker, invoke Spring Boot's `PropertiesLauncher` with `-Dloader.path`:

```bash
java -Dloader.path=/path/to/drivers \
  -cp inventory-service/build/libs/inventory-service-*.jar \
  org.springframework.boot.loader.launch.PropertiesLauncher
```

## Option 3: Custom Internal Build

For internal enterprise builds where your artefact policy permits redistribution, change `compileOnly(libs.oracle)` or `compileOnly(libs.db2)` to `implementation(...)` in [`inventory-service/build.gradle.kts`](../inventory-service/build.gradle.kts) and rebuild:

```bash
./gradlew :inventory-service:bootJar
```

## Verifying Driver & Capability Detection

Once started, an `ADMIN` user can verify the detected engine, Flyway vendor folder, executable skip-locked probe result, and effective reservation strategy via:

```bash
GET /api/admin/system/capabilities
```

Or view the **Database & Reservation Capabilities** card under the **Log Admin** tab in the Web UI.
