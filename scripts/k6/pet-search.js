import http from 'k6/http';
import { check } from 'k6';

/**
 * Load test for GET /public/pets/filter?keyword=... — the endpoint that shows
 * the trigram-index improvement. Seed data first:
 *   scripts/sql/seed_pets_bulk.sql
 *
 * Run against pet-service directly (default) or through the gateway:
 *   k6 run scripts/k6/pet-search.js
 *   BASE_URL=http://localhost:8090 PATH_PREFIX=/api k6 run scripts/k6/pet-search.js
 */
const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8082').replace(/\/$/, '');
const PATH_PREFIX = __ENV.PATH_PREFIX || '';
const KEYWORD = __ENV.KEYWORD || 'LoadTest';

export const options = {
  scenarios: {
    pet_search: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 10),
      duration: __ENV.DURATION || '30s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500', 'p(99)<1000'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(50)', 'p(95)', 'p(99)'],
};

export default function () {
  const url = `${BASE_URL}${PATH_PREFIX}/public/pets/filter?keyword=${encodeURIComponent(KEYWORD)}&page=0&size=20`;
  const res = http.get(url, { tags: { endpoint: 'pet-search' } });

  check(res, {
    'status is 200': (r) => r.status === 200,
    'has content': (r) => r.json('content') !== undefined,
  });
}
