import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE = __ENV.BASE_URL || 'http://frontend';   // nginx внутри docker-сети

export const options = {
    vus: 1,
    duration: '30s',
    thresholds: {
        http_req_failed: ['rate<0.01'],      // ошибок меньше 1 %
        http_req_duration: ['p(95)<500'],    // 95 % ответов быстрее 500 мс
        checks: ['rate>0.99'],
    },
};

export default function () {
    const res = http.get(`${BASE}/api/offers`);

    check(res, {
        'статус 200': (r) => r.status === 200,
        'вернулся список': (r) => Array.isArray(r.json()),
    });

    sleep(1);   // «пользователь думает» 1 с — иначе один VU долбит без пауз
}