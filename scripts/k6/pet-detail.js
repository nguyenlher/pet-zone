import http from 'k6/http';
import { check } from 'k6';

/**
 * Load test for GET /public/pets/{id}.
 *
 * Run against pet-service directly (default) or through the gateway:
 *   k6 run scripts/k6/pet-detail.js
 *   BASE_URL=http://localhost:8090 PATH_PREFIX=/api k6 run scripts/k6/pet-detail.js
 *
 * The script picks the first pet from the catalog during setup. Override with
 * PET_ID=<uuid> to always hit the same "hot" pet (useful for cache benchmarks).
 */
const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8082').replace(/\/$/, '');
const PATH_PREFIX = __ENV.PATH_PREFIX || '';

export const options = {
  scenarios: {
    pet_detail: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 20),
      duration: __ENV.DURATION || '30s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    // Target for the optimized version. A baseline run may breach it on purpose.
    http_req_duration: ['p(95)<500', 'p(99)<1000'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(50)', 'p(95)', 'p(99)'],
};

export function setup() {
  if (__ENV.PET_ID) {
    return { petId: __ENV.PET_ID };
  }

  const res = http.get(`${BASE_URL}${PATH_PREFIX}/public/pets?size=1`);
  check(res, { 'setup: list pets returns 200': (r) => r.status === 200 });

  const body = res.json();
  const petId = body && body.content && body.content.length > 0 ? body.content[0].id : null;
  if (!petId) {
    throw new Error('No pet found. Seed the database or pass PET_ID=<uuid>.');
  }
  return { petId };
}

export default function (data) {
  const res = http.get(`${BASE_URL}${PATH_PREFIX}/public/pets/${data.petId}`, {
    tags: { endpoint: 'pet-detail' },
  });

  check(res, {
    'status is 200': (r) => r.status === 200,
    'has X-Correlation-Id': (r) =>
      Object.keys(r.headers).some((key) => key.toLowerCase() === 'x-correlation-id'),
  });
}
