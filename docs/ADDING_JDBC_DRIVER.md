# Adding a JDBC Driver (Oracle & IBM DB2)

`inventory-service` bundles JDBC drivers for **PostgreSQL**, **MySQL** (also used for MariaDB), **Microsoft SQL Server**, and **H2** (test/dev).

Drivers with non-OSS or restricted redistribution licences—**Oracle (`ojdbc11`)** and **IBM DB2 (`jcc`)**—are declared as `compileOnly` in [`inventory-service/build.gradle.kts`](../inventory-service/build.gradle.kts) and are **not** packaged inside the distributed JAR or Docker image.

## Packaging Matrix

| Engine | Gradle scope | Driver artifact | Licence |
| :--- | :--- | :--- | :--- |
| PostgreSQL | `implementation` (bundled) | `org.postgresql:postgresql` | BSD-2-Clause |
| MySQL / MariaDB | `implementation` (bundled) | `com.mysql:mysql-connector-j` | GPL v2 with FOSS exception |
| SQL Server | `implementation` (bundled) | `com.microsoft.sqlserver:mssql-jdbc` | MIT |
| H2 (dev/test only) | `runtimeOnly` | `com.h2database:h2` | MPL 2.0 / EPL 1.0 |
| Oracle | `compileOnly` (BYO) | `com.oracle.database.jdbc:ojdbc11` | Oracle Free Use Terms |
| IBM DB2 | `compileOnly` (BYO) | `com.ibm.db2:jcc` | IBM licence agreement |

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
