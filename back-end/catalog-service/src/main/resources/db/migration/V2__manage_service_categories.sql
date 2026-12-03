ALTER TABLE service_packages DROP FOREIGN KEY fk_service_packages_category;
ALTER TABLE categories MODIFY id VARCHAR(40) NOT NULL;
ALTER TABLE service_packages MODIFY category_id VARCHAR(40) NOT NULL;
ALTER TABLE service_packages
    ADD CONSTRAINT fk_service_packages_category FOREIGN KEY (category_id) REFERENCES categories (id);

ALTER TABLE categories ADD COLUMN icon VARCHAR(64) NOT NULL DEFAULT 'grid-2x2';
ALTER TABLE categories ADD COLUMN display_order INTEGER NOT NULL DEFAULT 0;

UPDATE categories
SET name = 'Dọn dẹp nhà',
    description = 'Dịch vụ dọn dẹp định kỳ và tổng vệ sinh nhà cửa.',
    icon = 'sparkles',
    display_order = 1
WHERE id = 'cleaning';

UPDATE categories
SET name = 'Sửa chữa gia đình',
    description = 'Dịch vụ sửa chữa và bảo trì các hạng mục trong gia đình.',
    icon = 'wrench',
    display_order = 2
WHERE id = 'repair';

CREATE TABLE category_history (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    category_id VARCHAR(40) NOT NULL,
    admin_id VARCHAR(36) NOT NULL,
    action VARCHAR(24) NOT NULL,
    reason VARCHAR(1000),
    created_at TIMESTAMP(6) NOT NULL
);

CREATE INDEX idx_category_history_category_created ON category_history (category_id, created_at);
