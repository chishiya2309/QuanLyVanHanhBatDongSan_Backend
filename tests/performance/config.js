import http from 'k6/http';
import { check, fail } from 'k6';

export const BASE_URL = (__ENV.K6_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
export const LOGIN_NAME = __ENV.K6_LOGIN_NAME || '';
export const PASSWORD = __ENV.K6_PASSWORD || '';

export const STANDARD_THRESHOLDS = {
  http_req_failed: ['rate<0.01'],
  http_req_duration: ['p(95)<500', 'p(99)<1000'],
  checks: ['rate>0.99'],
};

export const CORE_ENDPOINTS = [
  { group: 'auth', name: 'auth_me', path: '/api/v1/auth/me' },
  { group: 'properties', name: 'buildings_list', path: '/api/v1/buildings' },
  { group: 'properties', name: 'rooms_search', path: '/api/v1/rooms/search?page=0&size=20' },
  { group: 'properties', name: 'assets_list', path: '/api/v1/assets?page=0&size=20' },
  { group: 'contracts', name: 'deposit_contracts', path: '/api/v1/deposit-contracts?page=0&size=20' },
  { group: 'contracts', name: 'rental_contracts', path: '/api/v1/rental-contracts?page=0&size=20' },
  { group: 'contracts', name: 'expiring_count', path: '/api/v1/rental-contracts/expiring-count' },
  { group: 'invoices', name: 'host_invoices', path: '/api/v1/invoices/host?page=0&size=20' },
  { group: 'reports', name: 'dashboard_summary', path: '/api/v1/dashboard/summary' },
  { group: 'reports', name: 'cash_ledger', path: '/api/v1/cash-ledger?page=0&size=20' },
  { group: 'reports', name: 'finance_report', path: '/api/v1/reports/finance?fromDate=2026-01-01&toDate=2026-12-31' },
  { group: 'reports', name: 'profit_loss_report', path: '/api/v1/reports/profit-loss?fromDate=2026-01-01&toDate=2026-12-31' },
];

function mergeCookieHeader(responses) {
  const jar = {};
  for (const res of responses) {
    if (!res || !res.cookies) continue;
    for (const [name, list] of Object.entries(res.cookies)) {
      if (Array.isArray(list) && list.length > 0) {
        jar[name] = list[list.length - 1].value;
      }
    }
  }
  return Object.entries(jar)
    .map(([k, v]) => `${k}=${v}`)
    .join('; ');
}

/**
 * Authenticates once in setup() using CSRF + POST /api/v1/auth/login
 * and returns a reusable Cookie header for all VUs.
 */
export function authenticate() {
  if (!LOGIN_NAME || !PASSWORD) {
    fail(
      'Missing credentials: set K6_LOGIN_NAME and K6_PASSWORD environment variables before running k6.'
    );
  }

  const csrfRes = http.get(`${BASE_URL}/api/v1/auth/csrf`, {
    tags: { group: 'auth', endpoint: 'auth_csrf' },
  });
  const csrfOk = check(csrfRes, {
    'csrf status 200': (r) => r.status === 200,
  });
  if (!csrfOk) {
    fail(`Failed to fetch CSRF token from ${BASE_URL}/api/v1/auth/csrf (HTTP ${csrfRes.status})`);
  }

  const csrfBody = csrfRes.json();
  const csrfToken = csrfBody && csrfBody.data ? csrfBody.data.token : '';
  const csrfHeader = (csrfBody && csrfBody.data && csrfBody.data.headerName) || 'X-XSRF-TOKEN';
  const csrfCookie = mergeCookieHeader([csrfRes]);

  const loginRes = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ loginName: LOGIN_NAME, password: PASSWORD }),
    {
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        [csrfHeader]: csrfToken,
        Cookie: csrfCookie,
      },
      tags: { group: 'auth', endpoint: 'auth_login' },
    }
  );

  const loginOk = check(loginRes, {
    'login status 200': (r) => r.status === 200,
  });
  if (!loginOk) {
    fail(`Login failed for ${LOGIN_NAME} (HTTP ${loginRes.status}): ${loginRes.body}`);
  }

  const cookieHeader = mergeCookieHeader([csrfRes, loginRes]);
  return { cookieHeader };
}

export function authParams(cookieHeader, ep) {
  return {
    headers: {
      Accept: 'application/json',
      Cookie: cookieHeader,
    },
    tags: {
      group: ep.group,
      endpoint: ep.name,
    },
  };
}

export function hitEndpoint(cookieHeader, ep) {
  const res = http.get(`${BASE_URL}${ep.path}`, authParams(cookieHeader, ep));
  check(res, {
    [`${ep.name} status 200`]: (r) => r.status === 200,
    [`${ep.name} valid JSON`]: (r) => {
      try {
        const parsed = r.json();
        return parsed !== null && typeof parsed === 'object';
      } catch {
        return false;
      }
    },
  });
  return res;
}

function fmt(num, digits = 2) {
  return typeof num === 'number' && !Number.isNaN(num) ? num.toFixed(digits) : 'N/A';
}

export function buildSummary(reportName, title, data) {
  const m = data.metrics || {};
  const dur = (m.http_req_duration && m.http_req_duration.values) || {};
  const reqs = (m.http_reqs && m.http_reqs.values) || {};
  const failed = (m.http_req_failed && m.http_req_failed.values) || {};
  const checksMetric = (m.checks && m.checks.values) || {};

  const errorRatePct = ((failed.rate || 0) * 100).toFixed(2);
  const checkRatePct = ((checksMetric.rate || 0) * 100).toFixed(2);
  const p95Pass = typeof dur['p(95)'] === 'number' && dur['p(95)'] < 500;
  const errPass = (failed.rate || 0) < 0.01;

  const md = [
    `# BÁO CÁO KIỂM THỬ HIỆU NĂNG API (k6) — ${title}`,
    '',
    `> **Base URL:** \`${BASE_URL}\`  `,
    `> **Thời điểm chạy:** ${new Date().toISOString()}  `,
    `> **Ngưỡng Rubric TC2.5:** \`http_req_failed < 1%\` · \`http_req_duration p(95) < 500ms\``,
    '',
    '## Kết quả tổng hợp',
    '',
    '| Chỉ số | Giá trị đo thực tế | Ngưỡng mục tiêu | Trạng thái |',
    '|---|---:|---:|---|',
    `| Tổng số HTTP requests | **${reqs.count || 0}** | — | OK |`,
    `| Throughput (RPS) | **${fmt(reqs.rate)} req/s** | — | OK |`,
    `| Tỉ lệ lỗi (\`http_req_failed\`) | **${errorRatePct}%** | < 1.00% | **${errPass ? 'PASS' : 'FAIL'}** |`,
    `| Tỉ lệ assertions đạt (\`checks\`) | **${checkRatePct}%** | > 99.00% | **${(checksMetric.rate || 0) > 0.99 ? 'PASS' : 'FAIL'}** |`,
    `| Thời gian phản hồi trung bình (\`avg\`) | **${fmt(dur.avg)} ms** | — | OK |`,
    `| Thời gian phản hồi \`p(50)\` (median) | **${fmt(dur.med)} ms** | — | OK |`,
    `| Thời gian phản hồi \`p(95)\` | **${fmt(dur['p(95)'])} ms** | < 500.00 ms | **${p95Pass ? 'PASS' : 'FAIL'}** |`,
    `| Thời gian phản hồi \`p(99)\` | **${fmt(dur['p(99)'])} ms** | < 1000.00 ms | **${(dur['p(99)'] || 0) < 1000 ? 'PASS' : 'FAIL'}** |`,
    `| Thời gian phản hồi tối đa (\`max\`) | **${fmt(dur.max)} ms** | — | OK |`,
    '',
  ].join('\n');

  const baseDir = 'tests/performance/reports';
  const { setup_data: _omittedSetupData, ...sanitizedData } = data;
  return {
    [`${baseDir}/${reportName}-summary.json`]: JSON.stringify(sanitizedData, null, 2),
    [`${baseDir}/${reportName}-summary.md`]: md,
    stdout:
      `\n=== k6 ${title} ===\n` +
      `Requests: ${reqs.count || 0} (${fmt(reqs.rate)} req/s)\n` +
      `Failed  : ${errorRatePct}% | Checks: ${checkRatePct}%\n` +
      `Latency : avg=${fmt(dur.avg)}ms | p50=${fmt(dur.med)}ms | p95=${fmt(dur['p(95)'])}ms | p99=${fmt(dur['p(99)'])}ms\n`,
  };
}
