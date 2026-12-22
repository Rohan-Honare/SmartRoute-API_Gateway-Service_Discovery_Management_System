#!/bin/bash
# Runs once, the first time the MySQL container starts with an empty data volume.
# Creates one schema and one restricted account per microservice (database-per-service):
# a service account can only access its own schema, never another service's data.
# Values come from the container environment (see docker-compose.yml and .env).

create_service_database() {
  local db_name="$1"
  local db_user="$2"
  local db_password="$3"

  echo "Creating schema ${db_name} for account ${db_user}"
  mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<EOSQL
CREATE DATABASE IF NOT EXISTS \`${db_name}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS '${db_user}'@'%' IDENTIFIED BY '${db_password}';
GRANT ALL PRIVILEGES ON \`${db_name}\`.* TO '${db_user}'@'%';
EOSQL
}

create_service_database user_db    "${USER_DB_USERNAME:-user_svc}"       "${USER_DB_PASSWORD:?USER_DB_PASSWORD is required}"
create_service_database product_db "${PRODUCT_DB_USERNAME:-product_svc}" "${PRODUCT_DB_PASSWORD:?PRODUCT_DB_PASSWORD is required}"
create_service_database order_db   "${ORDER_DB_USERNAME:-order_svc}"     "${ORDER_DB_PASSWORD:?ORDER_DB_PASSWORD is required}"
create_service_database payment_db "${PAYMENT_DB_USERNAME:-payment_svc}" "${PAYMENT_DB_PASSWORD:?PAYMENT_DB_PASSWORD is required}"
create_service_database gateway_db "${GATEWAY_DB_USERNAME:-gateway_svc}" "${GATEWAY_DB_PASSWORD:?GATEWAY_DB_PASSWORD is required}"

mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" -e "FLUSH PRIVILEGES;"
echo "SmartRoute databases are ready."
