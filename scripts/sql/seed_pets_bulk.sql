-- Synthetic data for load testing pet-service search.
-- Run against pet_db AFTER Liquibase has created the schema:
--
--   docker compose exec -T postgres psql -U postgres -d pet_db < scripts/sql/seed_pets_bulk.sql
--
-- Creates 50,000 available pets whose names all contain "LoadTest".
-- Use them with scripts/k6/pet-search.js to benchmark the trigram index.
\timing on

INSERT INTO pets (type_id, breed_id, name, gender, health_status, price, description, status, view_count, created_at, updated_at)
SELECT
    pt.id,
    b.id,
    'LoadTest Pet ' || g,
    CASE WHEN g % 2 = 0 THEN 'MALE' ELSE 'FEMALE' END,
    'EXCELLENT',
    1000000 + (g % 1000) * 10000,
    'Synthetic pet for load testing #' || g,
    'AVAILABLE',
    g % 5000,
    now() - ((g % 100000) || ' minutes')::interval,
    now()
FROM generate_series(1, 50000) AS g
CROSS JOIN LATERAL (
    SELECT id FROM pet_types ORDER BY name LIMIT 1
) AS pt
LEFT JOIN LATERAL (
    SELECT id FROM breeds WHERE pet_type_id = pt.id ORDER BY name LIMIT 1
) AS b ON true;

ANALYZE pets;
