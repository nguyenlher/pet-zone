-- pet_db performance indexes. Run the k6 baseline BEFORE applying.
--   docker compose exec -T postgres psql -U postgres -d pet_db < scripts/sql/pet_indexes.sql
-- CREATE INDEX CONCURRENTLY cannot run inside a transaction block.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_name_lower_trgm
    ON pets USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_status_created
    ON pets (status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_name_lower_trgm
    ON products USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_brand_lower_trgm
    ON products USING gin (lower(brand) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_selling
    ON products (status, sold_count DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_rated
    ON products (status, avg_rating DESC, total_reviews DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_status_created
    ON products (status, created_at DESC);

ANALYZE pets;
ANALYZE products;
