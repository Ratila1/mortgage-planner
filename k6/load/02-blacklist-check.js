import http from 'k6/http';
import { check } from 'k6';

const URL = (__ENV.BLACKLIST_URL || 'http://blacklist-service:8093/blacklist') + '/internal/v1/checks';
const KEY = __ENV.BLACKLIST_SERVICE_KEY || 'dev-blacklist-service-key-change-me';

export const options = {
    scenarios: {
        ramp: {
            executor: 'ramping-arrival-rate',
            startRate: 100,
            timeUnit: '1s',
            preAllocatedVUs: 200,
            maxVUs: 3000,                 // сервис начнёт тормозить — k6 добавит VU, чтобы держать поток
            stages: [
                { target: 1000, duration: '30s' },
                { target: 2500, duration: '30s' },
                { target: 5000, duration: '30s' },
                { target: 5000, duration: '1m' },   // держим 5000/с минуту — тут и видно, держит или нет
                { target: 0, duration: '15s' },
            ],
        },
    },
    summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
    thresholds: {
        http_req_failed: ['rate<0.01'],
        http_req_duration: ['p(95)<200', 'max<2000'],
        dropped_iterations: ['count<1000'],
    },
};

function randomPhone() {
    return '+37529' + String(Math.floor(Math.random() * 10_000_000)).padStart(7, '0');
}

export default function () {
    const body = JSON.stringify({
        phone: randomPhone(),
        lastName: 'Нагрузкин',
        firstName: 'Тест',
        birthDate: '1990-01-01',
    });

    const res = http.post(URL, body, {
        headers: { 'Content-Type': 'application/json', 'X-Service-Key': KEY },
        tags: { name: 'blacklist_check' },
    });

    check(res, {
        'статус 200': (r) => r.status === 200,
        'не в списке': (r) => r.json('blacklisted') === false,
    });
}