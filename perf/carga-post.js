import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const CLIENTE = 'NIT 901234567';
const CUENTA = '0012-3456-7804';

export const options = {
  scenarios: {
    post_transferencias: {
      executor: 'constant-arrival-rate',
      exec: 'crearTransferencia',
      rate: 20,
      timeUnit: '1s',
      duration: '2m',
      preAllocatedVUs: 40,
      maxVUs: 200,
    },
    get_saldo: {
      executor: 'constant-arrival-rate',
      exec: 'consultarSaldo',
      rate: 10,
      timeUnit: '1s',
      duration: '2m',
      preAllocatedVUs: 10,
      maxVUs: 50,
    },
  },
  thresholds: {
    'http_req_duration{endpoint:post}': ['p(95)<=1500'],
    'http_req_failed{endpoint:post}': ['rate<0.01'],
    'http_req_duration{endpoint:saldo}': ['p(95)<=300'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

function uuidv4() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}

export function crearTransferencia() {
  const res = http.post(
    `${BASE_URL}/v1/transferencias`,
    JSON.stringify({ cuentaOrigen: CUENTA, beneficiarioId: 'B-03', monto: 1000, descripcion: 'carga' }),
    {
      headers: {
        'Content-Type': 'application/json',
        'X-Documento-Cliente': CLIENTE,
        'Idempotency-Key': uuidv4(),
      },
      tags: { endpoint: 'post' },
      timeout: '10s',
    },
  );
  check(res, { 'POST 201 o 202': (r) => r.status === 201 || r.status === 202 });
}

export function consultarSaldo() {
  const res = http.get(`${BASE_URL}/v1/cuentas/${CUENTA}/saldo`, {
    headers: { 'X-Documento-Cliente': CLIENTE },
    tags: { endpoint: 'saldo' },
  });
  check(res, { 'saldo 200': (r) => r.status === 200 });
}
