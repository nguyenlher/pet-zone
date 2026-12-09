import http from 'k6/http';
import { check } from 'k6';

/**
 * Load test for POST /public/order/create (guest checkout, COD).
 *
 * Run against order-service directly (default) or through the gateway:
 *   k6 run scripts/k6/order-create.js
 *   BASE_URL=http://localhost:8090 PATH_PREFIX=/api k6 run scripts/k6/order-create.js
 *
 * WARNING: every iteration creates a real order and reserves stock.
 * Keep VUS/DURATION small, and clean up afterwards (order_db) with:
 *   DELETE FROM orders WHERE id IN (
 *     SELECT order_id FROM order_shipping_details WHERE name = 'k6 load test'
 *   );
 *   -- order_items / shipping details cascade; outbox rows may need manual cleanup,
 *   -- or simply reset the Docker volume after the benchmark.
 */
const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8084').replace(/\/$/, '');
const PATH_PREFIX = __ENV.PATH_PREFIX || '';

export const options = {
  scenarios: {
    order_create: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 5),
      duration: __ENV.DURATION || '15s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<800', 'p(99)<1500'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(50)', 'p(95)', 'p(99)'],
};

export function setup() {
  if (__ENV.PRODUCT_ID) {
    return { productId: __ENV.PRODUCT_ID };
  }

  const res = http.get(`${BASE_URL}${PATH_PREFIX}/public/products?size=1`);
  check(res, { 'setup: list products returns 200': (r) => r.status === 200 });

  const body = res.json();
  const productId = body && body.content && body.content.length > 0 ? body.content[0].id : null;
  if (!productId) {
    throw new Error('No product found. Seed the database or pass PRODUCT_ID=<uuid>.');
  }
  return { productId };
}

export default function (data) {
  const payload = JSON.stringify({
    items: [
      {
        itemType: 'PRODUCT',
        itemId: data.productId,
        quantity: 1,
      },
    ],
    shipping: {
      name: 'k6 load test',
      phone: '0900000000',
      address: '1 Load Test Street',
      city: 'Ho Chi Minh',
      paymentMethod: 'COD',
    },
  });

  const res = http.post(`${BASE_URL}${PATH_PREFIX}/public/order/create`, payload, {
    headers: { 'Content-Type': 'application/json' },
    tags: { endpoint: 'order-create' },
  });

  check(res, {
    'status is 200': (r) => r.status === 200,
    'has X-Correlation-Id': (r) =>
      Object.keys(r.headers).some((key) => key.toLowerCase() === 'x-correlation-id'),
  });
}
