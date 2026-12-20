import { group, sleep } from 'k6';
import {
  CORE_ENDPOINTS,
  STANDARD_THRESHOLDS,
  authenticate,
  buildSummary,
  hitEndpoint,
} from './config.js';

export const options = {
  vus: 1,
  iterations: 3,
  thresholds: STANDARD_THRESHOLDS,
};

export function setup() {
  return authenticate();
}

export default function (data) {
  const byGroup = {};
  for (const ep of CORE_ENDPOINTS) {
    if (!byGroup[ep.group]) byGroup[ep.group] = [];
    byGroup[ep.group].push(ep);
  }

  for (const [groupName, endpoints] of Object.entries(byGroup)) {
    group(groupName, () => {
      for (const ep of endpoints) {
        hitEndpoint(data.cookieHeader, ep);
      }
    });
  }
  sleep(0.5);
}

export function handleSummary(data) {
  return buildSummary('smoke', 'SMOKE TEST (5 Core API Groups)', data);
}
