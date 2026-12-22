-- SmartRoute reference schema (MySQL 8.4).
--
-- The services create their own tables at startup (Hibernate ddl-auto=update), so you do NOT need to run
-- this file to start the project. It documents what each service owns and can be used by a DBA who
-- prefers to create tables manually (then set spring.jpa.hibernate.ddl-auto=validate).
--
-- Database per service: five schemas, five accounts. There are NO foreign keys between schemas.
-- orders.user_id, order_items.product_id and payments.order_id / user_id are plain stored ids; the
-- owning service is asked for the real data through its REST API.

-- =====================================================================================
-- user_db  (owned by user-service)
-- =====================================================================================
CREATE DATABASE IF NOT EXISTS user_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE user_db;

CREATE TABLE roles (
  id   BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(30) NOT NULL,
  CONSTRAINT uk_roles_name UNIQUE (name)
);

CREATE TABLE users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  full_name     VARCHAR(100) NOT NULL,
  email         VARCHAR(150) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,           -- BCrypt hash, never the password
  phone         VARCHAR(20),
  enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at    DATETIME(6)  NOT NULL,
  updated_at    DATETIME(6)  NOT NULL,
  last_login_at DATETIME(6),
  CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE user_roles (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id),
  CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id)
);

-- =====================================================================================
-- product_db  (owned by product-service)
-- =====================================================================================
CREATE DATABASE IF NOT EXISTS product_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE product_db;

CREATE TABLE categories (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(100) NOT NULL,
  description VARCHAR(500),
  created_at  DATETIME(6)  NOT NULL,
  updated_at  DATETIME(6)  NOT NULL,
  CONSTRAINT uk_categories_name UNIQUE (name)
);

CREATE TABLE products (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  name           VARCHAR(150)   NOT NULL,
  description    VARCHAR(2000),
  sku            VARCHAR(50)    NOT NULL,
  price          DECIMAL(12, 2) NOT NULL,
  stock_quantity INT            NOT NULL,
  active         BOOLEAN        NOT NULL DEFAULT TRUE,
  image_url      VARCHAR(500),
  category_id    BIGINT         NOT NULL,
  created_at     DATETIME(6)    NOT NULL,
  updated_at     DATETIME(6)    NOT NULL,
  CONSTRAINT uk_products_sku UNIQUE (sku),
  CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
  CONSTRAINT ck_products_price CHECK (price > 0),
  CONSTRAINT ck_products_stock CHECK (stock_quantity >= 0),
  INDEX idx_products_name (name),
  INDEX idx_products_category (category_id),
  INDEX idx_products_active (active)
);

-- =====================================================================================
-- order_db  (owned by order-service)
-- =====================================================================================
CREATE DATABASE IF NOT EXISTS order_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE order_db;

CREATE TABLE orders (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id          BIGINT         NOT NULL,       -- id owned by user-service (no foreign key)
  user_email       VARCHAR(150)   NOT NULL,
  status           VARCHAR(20)    NOT NULL,       -- CREATED, PAID, PAYMENT_FAILED, SHIPPED, DELIVERED, CANCELLED
  total_amount     DECIMAL(12, 2) NOT NULL,
  currency         VARCHAR(3)     NOT NULL DEFAULT 'INR',
  shipping_address VARCHAR(500)   NOT NULL,
  payment_id       BIGINT,                        -- id owned by payment-service (no foreign key)
  created_at       DATETIME(6)    NOT NULL,
  updated_at       DATETIME(6)    NOT NULL,
  INDEX idx_orders_user (user_id),
  INDEX idx_orders_status (status),
  INDEX idx_orders_created (created_at)
);

CREATE TABLE order_items (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id     BIGINT         NOT NULL,
  product_id   BIGINT         NOT NULL,           -- id owned by product-service (no foreign key)
  product_name VARCHAR(150)   NOT NULL,           -- snapshot at purchase time
  unit_price   DECIMAL(12, 2) NOT NULL,           -- snapshot at purchase time
  quantity     INT            NOT NULL,
  line_total   DECIMAL(12, 2) NOT NULL,
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
  INDEX idx_order_items_order (order_id)
);

-- =====================================================================================
-- payment_db  (owned by payment-service) - SIMULATED payments, no card data is ever stored
-- =====================================================================================
CREATE DATABASE IF NOT EXISTS payment_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE payment_db;

CREATE TABLE payments (
  id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id              BIGINT         NOT NULL,  -- id owned by order-service (no foreign key)
  user_id               BIGINT         NOT NULL,
  amount                DECIMAL(12, 2) NOT NULL,
  currency              VARCHAR(3)     NOT NULL DEFAULT 'INR',
  method                VARCHAR(20)    NOT NULL,  -- CARD, UPI, NET_BANKING, WALLET (label only)
  status                VARCHAR(20)    NOT NULL,  -- SUCCESS, FAILED
  transaction_reference VARCHAR(64)    NOT NULL,  -- SIM-<uuid>
  failure_reason        VARCHAR(255),
  idempotency_key       VARCHAR(64),
  created_at            DATETIME(6)    NOT NULL,
  CONSTRAINT uk_payments_user_idempotency UNIQUE (user_id, idempotency_key),
  INDEX idx_payments_order (order_id),
  INDEX idx_payments_user (user_id),
  INDEX idx_payments_status (status),
  INDEX idx_payments_created (created_at)
);

-- =====================================================================================
-- gateway_db  (owned by api-gateway) - request audit log used by the monitoring dashboard
-- =====================================================================================
CREATE DATABASE IF NOT EXISTS gateway_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE gateway_db;

CREATE TABLE audit_logs (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  request_id    VARCHAR(64),
  method        VARCHAR(10)  NOT NULL,
  path          VARCHAR(500) NOT NULL,
  endpoint      VARCHAR(500) NOT NULL,            -- path with ids replaced by {id}
  status        INT          NOT NULL,
  duration_ms   BIGINT       NOT NULL,
  service_id    VARCHAR(100),
  instance      VARCHAR(150),                     -- host:port that served the request (load balancing)
  client_ip     VARCHAR(64),
  user_id       VARCHAR(64),
  error_message VARCHAR(500),
  created_at    DATETIME(6)  NOT NULL,
  INDEX idx_audit_created (created_at),
  INDEX idx_audit_status (status),
  INDEX idx_audit_service (service_id),
  INDEX idx_audit_endpoint (endpoint)
);
