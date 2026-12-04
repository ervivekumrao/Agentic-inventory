# Backup, Restore, and Disaster Recovery Runbook

## Recovery Objectives
- **RPO (Recovery Point Objective):** <= 5 minutes (WAL / binlog archiving) or 24 hours for nightly snapshot tiers.
- **RTO (Recovery Time Objective):** <= 30 minutes for certified relational engines (`PostgreSQL`, `MySQL`, `MariaDB`) and MongoDB catalog.

## 1. Relational Database Backups (`inventory-service`)

### PostgreSQL (Primary / Certified)
```bash
# Logical backup (custom format, compressed)
pg_dump -h "$DB_HOST" -p "${DB_PORT:-5432}" -U "$DB_USER" -Fc -f "inventory_$(date -u +%Y%m%dT%H%M%SZ).dump" inventory

# Restore into clean target database
pg_restore -h "$DB_HOST" -p "${DB_PORT:-5432}" -U "$DB_USER" --clean --if-exists -d inventory inventory_YYYYMMDDTHHMMSSZ.dump
```

### MySQL 8.4 / MariaDB 11 (Certified)
```bash
# Consistent point-in-time snapshot
mysqldump --single-transaction --routines --triggers -h "$DB_HOST" -u "$DB_USER" -p inventory > "inventory_$(date -u +%Y%m%dT%H%M%SZ).sql"

# Restore
mysql -h "$DB_HOST" -u "$DB_USER" -p inventory < inventory_YYYYMMDDTHHMMSSZ.sql
```

### Microsoft SQL Server (Nightly Supported)
```sql
BACKUP DATABASE [inventory]
TO DISK = N'/var/opt/mssql/backup/inventory.bak'
WITH FORMAT, MEDIANAME = 'InventoryBackup', NAME = 'Full Backup of inventory';
```

### Oracle / IBM DB2 (Experimental)
- **Oracle Data Pump:** `expdp "$DB_USER/$DB_PASSWORD@$DB_HOST:$DB_PORT/$ORACLE_SERVICE" schemas=INVENTORY directory=DATA_PUMP_DIR dumpfile=inventory.dmp`
- **IBM DB2:** `db2 "BACKUP DATABASE invdb ONLINE TO /backup COMPRESS INCLUDE LOGS"`

## 2. MongoDB Catalog Backup (`catalog-service`)
```bash
mongodump --uri="$SPRING_DATA_MONGODB_URI" --archive="catalog_$(date -u +%Y%m%dT%H%M%SZ).gz" --gzip
mongorestore --uri="$SPRING_DATA_MONGODB_URI" --archive=catalog_YYYYMMDDTHHMMSSZ.gz --gzip --drop
```

## 3. Post-Restore Disaster Recovery Verification
1. Start `inventory-service` and verify `/actuator/health/readiness` returns `UP` (`capabilityProbe` and `db` both pass).
2. Run `GET /api/admin/reconciliation` (requires `ROLE_ADMIN`) and confirm `driftedSkus == 0`.
3. Inspect `GET /api/admin/outbox/dead-letters` and replay any events stranded prior to the outage.
4. Perform monthly automated DR restore drills into a staging schema and verify row counts match source checksums.
