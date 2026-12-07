-- Runs once, on first start of the MySQL container.
CREATE DATABASE IF NOT EXISTS revio_auth_db    CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS revio_review_db  CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS revio_receipt_db CHARACTER SET utf8mb4;
-- The application user (MYSQL_USER) gets only the three Revio databases, not the whole server.
GRANT ALL PRIVILEGES ON revio_auth_db.*    TO 'revio'@'%';
GRANT ALL PRIVILEGES ON revio_review_db.*  TO 'revio'@'%';
GRANT ALL PRIVILEGES ON revio_receipt_db.* TO 'revio'@'%';
FLUSH PRIVILEGES;
