import http from 'k6/http';
import { check, fail } from 'k6';
import exec from 'k6/execution';

const BASE = __ENV.BASE_URL || 'http://frontend';
const CLIENTS = Number(__ENV.CLIENTS || 1000);
const CLIENT_PASSWORD = 'Seed12345';
const LOAN_TYPE = 'a1111111-1111-1111-1111-111111111111';
const JSON_HEADERS = { 'Content-Type': 'application/json' };

export const options = {
    scenarios: {
        submit: {
            executor: 'shared-iterations',
            vus: 50,
            iterations: CLIENTS,
            maxDuration: '15m',
        },
    },
    summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
    thresholds: {
        'http_req_duration{name:submit}': ['p(95)<1000'],
        'http_req_failed{name:submit}': ['rate<0.01'],
        'http_req_duration{name:login}': ['p(95)<1000'],
    },
};

function login(email, password) {
    const res = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email, password }), {
        headers: JSON_HEADERS,
        tags: { name: 'login' },
    });
    if (!check(res, { 'вход 200': (r) => r.status === 200 })) {
        fail(`вход ${email}: ${res.status} ${res.body}`);
    }
    return `Bearer ${res.json('accessToken')}`;
}

export default function () {
    const n = exec.scenario.iterationInTest + 1;               // 1..1000
    const email = `load${String(n).padStart(4, '0')}@load.local`;
    const token = login(email, CLIENT_PASSWORD);

    const body = {
        loanTypeId: LOAN_TYPE,
        amount: 1500,
        termDays: 14,
        profile: {
            lastName: 'Нагрузка',
            firstName: `Клиент${n}`,
            middleName: null,
            phone: '+37544' + String(n).padStart(7, '0'),
            monthlyIncome: 2000,
            birthDate: '1981-05-02',
            sex: n % 2 === 0 ? 'FEMALE' : 'MALE',
            country: 'BY',
            city: 'Минск',
        },
    };

    const res = http.post(`${BASE}/api/loans/applications`, JSON.stringify(body), {
        headers: { ...JSON_HEADERS, Authorization: token },
        tags: { name: 'submit' },
    });
    check(res, { 'заявка 201': (r) => r.status === 201 });
}