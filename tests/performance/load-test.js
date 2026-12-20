import { group, sleep } from 'k6';
import {
  CORE_ENDPOINTS,
  STANDARD_THRESHOLDS,
  authenticate,
  buildSummary,
  hitEndpoint,
} from './config.js';

export const options = {
  stages: [
    { duration: '15s', target: 10 }, // Ramp-up: 0 -> 10 VUs
    { duration: '45s', target: 20 }, // Steady load: 20 concurrent VUs
    { duration: '15s', target: 0 },  // Ramp-down: 20 -> 0 VUs
  ],
  thresholds: STANDARD_THRESHOLDS,
};

export function setup() {
  return authenticate();
}

export default function (data) {
  // Realistic Host browsing cycle across all 5 core domains
  group('auth_and_properties', () => {
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[0]); // /auth/me
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[1]); // /buildings
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[2]); // /rooms/search
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[3]); // /assets
  });

  group('contracts_and_invoices', () => {
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[4]); // /deposit-contracts
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[5]); // /rental-contracts
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[6]); // /rental-contracts/expiring-count
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[7]); // /invoices/host
  });

  group('reports_and_cash_ledger', () => {
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[8]);  // /dashboard/summary
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[9]);  // /cash-ledger
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[10]); // /reports/finance
    hitEndpoint(data.cookieHeader, CORE_ENDPOINTS[11]); // /reports/profit-loss
  });

  sleep(0.3);
}

export function handleSummary(data) {
  return buildSummary('load', 'LOAD TEST (Ramping 0 -> 20 -> 0 VUs)', data);
}
