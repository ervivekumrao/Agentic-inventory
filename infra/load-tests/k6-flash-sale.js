/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import http from 'k6/http';
import { check, fail } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8081';
const ADMIN_USER = __ENV.ADMIN_USER || 'admin';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD || 'admin123';
const HOT_SKU = __ENV.HOT_SKU || `HOT-FLASH-${Date.now()}`;
const HOT_STOCK = parseInt(__ENV.HOT_STOCK || '2000', 10);
const BURST_VUS = parseInt(__ENV.BURST_VUS || '500', 10);
const BURST_DURATION = __ENV.BURST_DURATION || '20s';
const SUMMARY_PATH = __ENV.K6_SUMMARY_PATH || 'k6-flash-sale-summary.json';

const successfulReserves = new Counter('successful_reserves');
const congested429 = new Counter('congested_429');
const insufficientStock409 = new Counter('insufficient_stock_409');
const server5xx = new Counter('server_5xx');
const hotReserveDuration = new Trend('hot_reserve_duration', true);
const steadyGetDuration = new Trend('steady_get_duration', true);

export const options = {
  scenarios: {
    flash_sale_burst: {
      executor: 'ramping-vus',
      exec: 'flashSaleReserve',
      startVUs: 100,
      stages: [
        { duration: '5s', target: BURST_VUS },
        { duration: BURST_DURATION, target: BURST_VUS },
        { duration: '5s', target: 0 },
      ],
      gracefulRampDown: '5s',
    },
    steady_reads: {
      executor: 'constant-vus',
      exec: 'steadyTraffic',
      vus: 20,
      duration: '30s',
    },
  },
  thresholds: {
    server_5xx: ['rate<0.01'],
    hot_reserve_duration: ['p(95)<3000'],
    steady_get_duration: ['p(95)<2000'],
  },
};

function loginSession(username, password) {
  const csrfRes = http.get(`${BASE_URL}/api/auth/csrf`);
  const xsrfCookie = csrfRes.cookies['XSRF-TOKEN'] && csrfRes.cookies['XSRF-TOKEN'][0]
    ? csrfRes.cookies['XSRF-TOKEN'][0].value
    : csrfRes.json('token');

  const loginRes = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ username, password }),
    {
      headers: {
        'Content-Type': 'application/json',
        'X-XSRF-TOKEN': xsrfCookie || '',
      },
    }
  );

  check(loginRes, {
    'login succeeded (200)': (r) => r.status === 200,
  });

  const accessToken = loginRes.json('accessToken');
  const postLoginXsrf = (loginRes.cookies['XSRF-TOKEN'] && loginRes.cookies['XSRF-TOKEN'][0])
    ? loginRes.cookies['XSRF-TOKEN'][0].value
    : xsrfCookie;

  return {
    token: accessToken,
    xsrf: postLoginXsrf || '',
  };
}

export function setup() {
  const session = loginSession(ADMIN_USER, ADMIN_PASSWORD);
  const authHeaders = {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${session.token}`,
    'X-XSRF-TOKEN': session.xsrf,
  };

  const createRes = http.post(
    `${BASE_URL}/api/inventory`,
    JSON.stringify({
      sku: HOT_SKU,
      quantity: HOT_STOCK,
      reorderThreshold: 10,
      warehouseLocation: 'Central-Hub',
    }),
    { headers: authHeaders }
  );

  if (createRes.status !== 201 && createRes.status !== 200) {
    fail(`Failed to seed hot SKU ${HOT_SKU}: HTTP ${createRes.status} ${createRes.body}`);
  }

  return {
    hotSku: HOT_SKU,
    hotStock: HOT_STOCK,
    token: session.token,
    xsrf: session.xsrf,
  };
}

export function flashSaleReserve(data) {
  const resId = `k6-${__VU}-${__ITER}-${Date.now()}`;
  const res = http.post(
    `${BASE_URL}/api/inventory/reservations/reserve`,
    JSON.stringify({
      sku: data.hotSku,
      quantity: 1,
      reservationId: resId,
      ttlSeconds: 300,
    }),
    {
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${data.token}`,
        'X-XSRF-TOKEN': data.xsrf,
      },
      tags: { scenario: 'flash_sale_burst' },
    }
  );

  hotReserveDuration.add(res.timings.duration);

  if (res.status === 201 || res.status === 200) {
    successfulReserves.add(1);
  } else if (res.status === 429) {
    congested429.add(1);
  } else if (res.status === 409 || res.status === 400) {
    insufficientStock409.add(1);
  } else if (res.status >= 500) {
    server5xx.add(1);
  }

  check(res, {
    'reserve returned non-5xx expected outcome': (r) => [200, 201, 400, 409, 429].includes(r.status),
  });
}

export function steadyTraffic(data) {
  const res = http.get(`${BASE_URL}/api/inventory?page=0&size=25`, {
    headers: {
      Authorization: `Bearer ${data.token}`,
    },
    tags: { scenario: 'steady_reads' },
  });
  steadyGetDuration.add(res.timings.duration);

  if (res.status >= 500) {
    server5xx.add(1);
  }
  check(res, {
    'steady GET /api/inventory is 200': (r) => r.status === 200,
  });
}

export function teardown(data) {
  const headers = {
    Authorization: `Bearer ${data.token}`,
  };

  const reconRes = http.get(`${BASE_URL}/api/admin/reconciliation`, { headers });
  const reconOk = check(reconRes, {
    'reconciliation endpoint 200': (r) => r.status === 200,
    'zero reconciliation drift': (r) => r.json('driftedSkus') === 0 && r.json('status') === 'HEALTHY',
  });
  if (!reconOk) {
    fail(`Reconciliation check failed after flash-sale burst: ${reconRes.status} ${reconRes.body}`);
  }

  const poolRes = http.get(`${BASE_URL}/api/inventory/reservations/pool/${encodeURIComponent(data.hotSku)}`, { headers });
  check(poolRes, {
    'pool status 200': (r) => r.status === 200,
    'reserved units never exceed seeded hot stock': (r) => (r.json('reservedCount') || 0) <= data.hotStock,
  });

  const promRes = http.get(`${BASE_URL}/actuator/prometheus`, { headers });
  if (promRes.status === 200) {
    const match = promRes.body.match(/hikaricp_connections_pending\{[^}]*\}\s+([0-9.]+)/);
    const pending = match ? parseFloat(match[1]) : 0;
    check(pending, {
      'Hikari pending connections under cap (< 20)': (val) => val < 20,
    });
  }
}

export function handleSummary(data) {
  const reserves = data.metrics.successful_reserves ? data.metrics.successful_reserves.values.count : 0;
  const failures5xx = data.metrics.server_5xx ? data.metrics.server_5xx.values.count : 0;
  const totalRequests = data.metrics.http_reqs ? data.metrics.http_reqs.values.count : 1;
  const errorRate5xx = failures5xx / totalRequests;

  if (reserves > HOT_STOCK) {
    throw new Error(`Oversell detected: successful_reserves (${reserves}) > HOT_STOCK (${HOT_STOCK})`);
  }
  if (errorRate5xx > 0.01) {
    throw new Error(`Excessive server errors detected: server_5xx=${failures5xx} (${(errorRate5xx * 100).toFixed(2)}%)`);
  }

  return {
    [SUMMARY_PATH]: JSON.stringify(data, null, 2),
  };
}
