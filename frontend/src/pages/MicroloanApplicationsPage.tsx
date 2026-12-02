import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import {
  api,
  errorMessage,
  type MicroloanApplication,
  type MicroloanApplicationStatus,
} from '../api';
import { Alert, Badge, Button, Card, EmptyState, PageTitle, Skeleton } from '../components/ui';
import { formatDate, formatDateTime, formatMoney } from '../lib/format';

export const MICROLOAN_STATUS_LABELS: Record<MicroloanApplicationStatus, string> = {
  SUBMITTED: 'На рассмотрении',
  REJECTED: 'Отклонена',
  CANCELLED: 'Отменена',
  ACTIVE: 'Заём выдан',
  OVERDUE: 'Просрочен',
  EXPIRED: 'Предложение истекло',
  REPAID: 'Погашен',
};

export const MICROLOAN_STATUS_TONES: Record<MicroloanApplicationStatus, 'money' | 'stamp' | 'gold' | 'neutral'> = {
  SUBMITTED: 'gold',
  REJECTED: 'stamp',
  CANCELLED: 'neutral',
  ACTIVE: 'money',
  OVERDUE: 'stamp',
  EXPIRED: 'neutral',
  REPAID: 'neutral',
};

/** Пока есть заявка или заём в этих статусах, новую подать нельзя (один активный займ). */
const BLOCKING: MicroloanApplicationStatus[] = ['SUBMITTED', 'ACTIVE', 'OVERDUE'];
/** Клиент может отменить заявку, пока её рассматривают. */
const CANCELLABLE: MicroloanApplicationStatus[] = ['SUBMITTED'];
/** Договор можно запросить после выдачи, в том числе при просрочке и после погашения. */
const CONTRACT_AVAILABLE: MicroloanApplicationStatus[] = ['ACTIVE', 'OVERDUE', 'REPAID'];

export function MicroloanApplicationsPage() {
  const navigate = useNavigate();
  const [applications, setApplications] = useState<MicroloanApplication[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(
    () =>
      api
        .listMyMicroloanApplications()
        .then((list) => {
          setApplications(list);
          setError(null);
        })
        .catch((err) => setError(errorMessage(err))),
    [],
  );

  useEffect(() => {
    load();
  }, [load]);

  const cancel = async (id: string) => {
    setBusyId(id);
    try {
      await api.cancelMicroloanApplication(id);
      await load();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const canApply = applications !== null && !applications.some((a) => BLOCKING.includes(a.status));

  return (
    <div className="space-y-8">
      <PageTitle eyebrow="Личный кабинет" title="Мои заявки на микрозайм">
        {canApply && <Button onClick={() => navigate('/microloan')}>+ Новая заявка</Button>}
      </PageTitle>

      {error && <Alert>{error}</Alert>}
      {notice && (
        <Alert tone="money">
          {notice} <Link to="/notifications" className="font-semibold underline underline-offset-4">Уведомления →</Link>
        </Alert>
      )}

      {applications === null ? (
        !error && (
          <div className="card p-5 sm:p-6" aria-hidden="true"><Skeleton className="h-48" /></div>
        )
      ) : applications.length === 0 ? (
        <EmptyState
          title="Заявок пока нет"
          text="Выберите сумму и срок в калькуляторе и оформите заявку."
          action={<Button onClick={() => navigate('/microloan')}>Перейти к калькулятору</Button>}
          emoji="📋"
        />
      ) : (
        <Card>
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-paper-2/70 text-left text-xs uppercase tracking-wider text-ink-3">
                <tr>
                  <th className="p-4 font-semibold">Тип займа</th>
                  <th className="p-4 text-right font-semibold">Сумма</th>
                  <th className="p-4 text-right font-semibold">К возврату</th>
                  <th className="p-4 text-right font-semibold">Срок</th>
                  <th className="p-4 font-semibold">Статус</th>
                  <th className="p-4 font-semibold">Создана</th>
                  <th className="p-4" />
                </tr>
              </thead>
              <tbody>
                {applications.map((app) => (
                  <ApplicationRow
                    key={app.id}
                    app={app}
                    busyId={busyId}
                    onCancel={() => cancel(app.id)}
                    onRequestContract={async () => {
                      setBusyId(app.id);
                      setError(null);
                      setNotice(null);
                      try {
                        await api.requestContract(app.id);
                        setNotice('Готовим договор в PDF. Когда он будет готов, появится уведомление.');
                      } catch (err) {
                        setError(errorMessage(err));
                      } finally {
                        setBusyId(null);
                      }
                    }}
                  />
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  );
}

function ApplicationRow({
  app,
  busyId,
  onCancel,
  onRequestContract,
}: {
  app: MicroloanApplication;
  busyId: string | null;
  onCancel: () => void;
  onRequestContract: () => void;
}) {
  return (
    <tr className="border-t border-line/60 align-top last:border-0">
      <td className="p-4 font-semibold">{app.typeName}</td>
      <td className="num p-4 text-right">{formatMoney(app.amount)}</td>
      <td className="num p-4 text-right text-stamp">{formatMoney(app.totalAmount)}</td>
      <td className="p-4 text-right">{app.termDays} дн.</td>
      <td className="p-4">
        <Badge tone={MICROLOAN_STATUS_TONES[app.status]}>{MICROLOAN_STATUS_LABELS[app.status]}</Badge>
        {app.status === 'REJECTED' && app.rejectionReason && (
          <p className="mt-1 max-w-xs text-xs text-ink-3">Причина: {app.rejectionReason}</p>
        )}
        {app.status === 'ACTIVE' && app.dueDate && (
          <p className="mt-1 text-xs text-ink-3">Вернуть до {formatDate(app.dueDate)}</p>
        )}
        {app.status === 'OVERDUE' && (
          <p className="mt-1 max-w-xs text-xs font-semibold text-stamp">
            Просрочка {app.overdueDays ?? 0} дн. Погасите заём, чтобы не попасть в чёрный список.
          </p>
        )}
      </td>
      <td className="p-4 text-ink-3">{formatDateTime(app.createdAt)}</td>
      <td className="p-4 text-right">
        <div className="flex justify-end gap-2">
          {CONTRACT_AVAILABLE.includes(app.status) && (
            <Button size="sm" variant="secondary" loading={busyId === app.id} onClick={onRequestContract}>
              Запросить договор (PDF)
            </Button>
          )}
          {CANCELLABLE.includes(app.status) && (
            <Button size="sm" variant="ghost" loading={busyId === app.id} onClick={onCancel}>
              Отменить
            </Button>
          )}
        </div>
      </td>
    </tr>
  );
}
