// API-metrics tab of the Analytics page (moderator-only, sits next to the games dashboard).
// Reads the aggregated metrics the backend collects per request:
//   GET    /api/metrics                      → { totalCount, totalDuration, avgDuration, endpoints[] }
//   GET    /api/metrics/users?page&size      → UserStat[]        (paged, sorted by total duration)
//   GET    /api/metrics/users/{userId}       → overview for one user (endpoints[] = their breakdown)
//   GET    /api/metrics/endpoint?endpoint=   → MethodStat[]      (one endpoint, split by method)
//   DELETE /api/metrics                      → wipe (owner only)
// Durations are nanoseconds (System.nanoTime); everything is ordered by total duration so the
// heaviest endpoints / users float to the top — the point of the view.

import { useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Activity, Clock, Gauge, Hash, Trash2, X } from 'lucide-react';
import clsx from 'clsx';

import { api, ApiError } from '@/shared/api/client';
import { errorMessage } from '@/shared/api/errors';
import { useMyCapabilities } from '@/shared/lib/roles';
import Card from '@/shared/ui/Card';
import Button from '@/shared/ui/Button';
import Spinner from '@/shared/ui/Spinner';

const STALE = 30 * 1000;
const PAGE_SIZE = 50;

interface EndpointStat {
  method: string;
  endpoint: string;
  count: number;
  durationSum: number;
  avgDuration: number;
}
interface UserStat {
  userId: number;
  count: number;
  durationSum: number;
  avgDuration: number;
}
interface MethodStat {
  method: string;
  count: number;
  durationSum: number;
  avgDuration: number;
}
interface Overview {
  totalCount: number;
  totalDuration: number;
  avgDuration: number;
  endpoints: EndpointStat[];
}

const fmtCount = (n: number) => n.toLocaleString('ru-RU');

/** Nanoseconds → the largest sensible unit, so a 340 µs and a 2.1 s row are both readable. */
function fmtDuration(nanos: number): string {
  if (nanos < 1_000) return `${Math.round(nanos)} нс`;
  if (nanos < 1_000_000) return `${(nanos / 1_000).toFixed(1)} мкс`;
  if (nanos < 1_000_000_000) return `${(nanos / 1_000_000).toFixed(1)} мс`;
  return `${(nanos / 1_000_000_000).toFixed(2)} с`;
}

const METHOD_TINT: Record<string, string> = {
  GET: 'text-ton',
  POST: 'text-win',
  PUT: 'text-ton',
  PATCH: 'text-ton',
  DELETE: 'text-lose',
};
const methodTint = (m: string) => METHOD_TINT[m] ?? 'text-muted';

function StatCard({ icon, label, children }: { icon: React.ReactNode; label: string; children: React.ReactNode }) {
  return (
    <Card className="flex flex-col gap-1.5 p-4">
      <div className="flex items-center gap-1.5 text-muted">
        {icon}
        <span className="text-xs font-medium uppercase tracking-wide">{label}</span>
      </div>
      <span className="font-mono text-lg font-semibold tabular-nums text-fg">{children}</span>
    </Card>
  );
}

function MethodBadge({ method }: { method: string }) {
  return <span className={clsx('font-mono text-xs font-semibold', methodTint(method))}>{method}</span>;
}

/** Endpoint aggregates table — the method+endpoint breakdown, already sorted by the backend
 *  (total duration desc). Rows are clickable to drill into one endpoint's per-method split. */
function EndpointTable({
  rows,
  onPick,
}: {
  rows: EndpointStat[];
  onPick?: (endpoint: string) => void;
}) {
  return (
    <Card className="overflow-hidden p-0">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[36rem] text-sm">
          <thead>
            <tr className="border-b border-edge text-left text-xs uppercase tracking-wide text-muted">
              <th className="px-4 py-3 font-medium">Метод</th>
              <th className="px-4 py-3 font-medium">Эндпоинт</th>
              <th className="px-4 py-3 text-right font-medium">Запросов</th>
              <th className="px-4 py-3 text-right font-medium">Ср. время</th>
              <th className="px-4 py-3 text-right font-medium">Суммарно</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-edge font-mono tabular-nums">
            {rows.map((r) => (
              <tr
                key={`${r.method} ${r.endpoint}`}
                onClick={onPick ? () => onPick(r.endpoint) : undefined}
                className={clsx(onPick && 'cursor-pointer transition-colors hover:bg-panel-2')}
              >
                <td className="px-4 py-3">
                  <MethodBadge method={r.method} />
                </td>
                <td className="px-4 py-3 font-sans text-fg">{r.endpoint}</td>
                <td className="px-4 py-3 text-right text-fg">{fmtCount(r.count)}</td>
                <td className="px-4 py-3 text-right text-muted">{fmtDuration(r.avgDuration)}</td>
                <td className="px-4 py-3 text-right font-semibold text-fg">{fmtDuration(r.durationSum)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}

/* ── drill-downs ─────────────────────────────────────────────────────────────── */

function EndpointDrill({ endpoint, onClose }: { endpoint: string; onClose: () => void }) {
  const query = useQuery({
    queryKey: ['metrics', 'endpoint', endpoint],
    queryFn: () => api.get<MethodStat[]>(`/metrics/endpoint?endpoint=${encodeURIComponent(endpoint)}`),
    staleTime: STALE,
  });
  return (
    <Card className="p-0">
      <DrillHeader title={endpoint} subtitle="Разбивка по методам" onClose={onClose} />
      {query.isLoading ? (
        <div className="grid h-24 place-items-center">
          <Spinner size={22} />
        </div>
      ) : query.isError ? (
        <p className="p-5 text-sm text-lose">{errorMessage(query.error, 'Не удалось загрузить')}</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-edge text-left text-xs uppercase tracking-wide text-muted">
                <th className="px-4 py-3 font-medium">Метод</th>
                <th className="px-4 py-3 text-right font-medium">Запросов</th>
                <th className="px-4 py-3 text-right font-medium">Ср. время</th>
                <th className="px-4 py-3 text-right font-medium">Суммарно</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-edge font-mono tabular-nums">
              {(query.data ?? []).map((r) => (
                <tr key={r.method}>
                  <td className="px-4 py-3">
                    <MethodBadge method={r.method} />
                  </td>
                  <td className="px-4 py-3 text-right text-fg">{fmtCount(r.count)}</td>
                  <td className="px-4 py-3 text-right text-muted">{fmtDuration(r.avgDuration)}</td>
                  <td className="px-4 py-3 text-right font-semibold text-fg">{fmtDuration(r.durationSum)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

function UserDrill({ userId, onClose }: { userId: number; onClose: () => void }) {
  const query = useQuery({
    queryKey: ['metrics', 'user', userId],
    queryFn: () => api.get<Overview>(`/metrics/users/${userId}`),
    staleTime: STALE,
  });
  const label = userId === 0 ? 'Гость' : `Пользователь #${userId}`;
  return (
    <Card className="p-0">
      <DrillHeader title={label} subtitle="Разбивка по эндпоинтам" onClose={onClose} />
      {query.isLoading ? (
        <div className="grid h-24 place-items-center">
          <Spinner size={22} />
        </div>
      ) : query.isError ? (
        <p className="p-5 text-sm text-lose">{errorMessage(query.error, 'Не удалось загрузить')}</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-edge text-left text-xs uppercase tracking-wide text-muted">
                <th className="px-4 py-3 font-medium">Метод</th>
                <th className="px-4 py-3 font-medium">Эндпоинт</th>
                <th className="px-4 py-3 text-right font-medium">Запросов</th>
                <th className="px-4 py-3 text-right font-medium">Суммарно</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-edge font-mono tabular-nums">
              {(query.data?.endpoints ?? []).map((r) => (
                <tr key={`${r.method} ${r.endpoint}`}>
                  <td className="px-4 py-3">
                    <MethodBadge method={r.method} />
                  </td>
                  <td className="px-4 py-3 font-sans text-fg">{r.endpoint}</td>
                  <td className="px-4 py-3 text-right text-fg">{fmtCount(r.count)}</td>
                  <td className="px-4 py-3 text-right font-semibold text-fg">{fmtDuration(r.durationSum)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

function DrillHeader({ title, subtitle, onClose }: { title: string; subtitle: string; onClose: () => void }) {
  return (
    <div className="flex items-start justify-between gap-3 border-b border-edge px-4 py-3">
      <div className="min-w-0">
        <p className="truncate font-mono text-sm font-semibold text-fg">{title}</p>
        <p className="text-xs text-muted">{subtitle}</p>
      </div>
      <button
        type="button"
        onClick={onClose}
        aria-label="Закрыть"
        className="shrink-0 rounded-lg p-1 text-muted transition-colors hover:bg-panel-2 hover:text-fg"
      >
        <X size={16} strokeWidth={2} />
      </button>
    </div>
  );
}

/* ── users table (paged) ─────────────────────────────────────────────────────── */

function UsersSection({ onPick }: { onPick: (userId: number) => void }) {
  const [page, setPage] = useState(0);
  const query = useQuery({
    queryKey: ['metrics', 'users', page],
    queryFn: () => api.get<UserStat[]>(`/metrics/users?page=${page}&size=${PAGE_SIZE}`),
    staleTime: STALE,
    placeholderData: (prev) => prev,
  });
  const rows = query.data ?? [];
  // Cursor-less: a full page means there may be more; a short page is the end (project convention).
  const hasNext = rows.length === PAGE_SIZE;

  return (
    <div className="flex flex-col gap-3">
      <div className="flex items-center justify-between">
        <h2 className="text-sm font-semibold text-fg">Нагрузка по пользователям</h2>
        <span className="text-xs text-muted">по суммарному времени</span>
      </div>
      <Card className="overflow-hidden p-0">
        <div className="overflow-x-auto">
          <table className="w-full min-w-[32rem] text-sm">
            <thead>
              <tr className="border-b border-edge text-left text-xs uppercase tracking-wide text-muted">
                <th className="px-4 py-3 font-medium">Пользователь</th>
                <th className="px-4 py-3 text-right font-medium">Запросов</th>
                <th className="px-4 py-3 text-right font-medium">Ср. время</th>
                <th className="px-4 py-3 text-right font-medium">Суммарно</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-edge font-mono tabular-nums">
              {rows.map((r) => (
                <tr
                  key={r.userId}
                  onClick={() => onPick(r.userId)}
                  className="cursor-pointer transition-colors hover:bg-panel-2"
                >
                  <td className="px-4 py-3 font-sans text-fg">
                    {r.userId === 0 ? <span className="text-muted">Гость</span> : `#${r.userId}`}
                  </td>
                  <td className="px-4 py-3 text-right text-fg">{fmtCount(r.count)}</td>
                  <td className="px-4 py-3 text-right text-muted">{fmtDuration(r.avgDuration)}</td>
                  <td className="px-4 py-3 text-right font-semibold text-fg">{fmtDuration(r.durationSum)}</td>
                </tr>
              ))}
              {rows.length === 0 ? (
                <tr>
                  <td colSpan={4} className="px-4 py-6 text-center font-sans text-sm text-muted">
                    Нет данных
                  </td>
                </tr>
              ) : null}
            </tbody>
          </table>
        </div>
      </Card>
      {(page > 0 || hasNext) && (
        <div className="flex items-center justify-between">
          <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
            Назад
          </Button>
          <span className="text-xs text-muted">Стр. {page + 1}</span>
          <Button variant="ghost" size="sm" disabled={!hasNext} onClick={() => setPage((p) => p + 1)}>
            Далее
          </Button>
        </div>
      )}
    </div>
  );
}

/* ── modal shell for drill-downs ─────────────────────────────────────────────── */
function Modal({ onClose, children }: { onClose: () => void; children: ReactNode }) {
  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') onClose();
    }
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onClose]);
  return (
    <div className="fixed inset-0 z-50 grid place-items-center p-4" role="dialog" aria-modal="true">
      <div className="absolute inset-0 bg-black/60 backdrop-blur-sm" aria-hidden onClick={onClose} />
      <div className="relative z-10 max-h-[85vh] w-full max-w-lg overflow-y-auto">{children}</div>
    </div>
  );
}

/* ── panel ───────────────────────────────────────────────────────────────────── */

export default function ApiMetricsPanel() {
  const { isOwner } = useMyCapabilities();
  const qc = useQueryClient();
  const [endpoint, setEndpoint] = useState<string | null>(null);
  const [userId, setUserId] = useState<number | null>(null);

  const overview = useQuery({
    queryKey: ['metrics', 'overview'],
    queryFn: () => api.get<Overview>('/metrics'),
    staleTime: STALE,
  });

  const wipe = useMutation<void, ApiError, void>({
    mutationFn: () => api.del<void>('/metrics'),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['metrics'] }),
  });

  if (overview.isLoading) {
    return (
      <div className="grid min-h-[30vh] place-items-center">
        <Spinner size={32} />
      </div>
    );
  }
  if (overview.isError) {
    return (
      <Card className="p-8 text-center text-sm text-lose">
        {errorMessage(overview.error, 'Не удалось загрузить метрики')}
      </Card>
    );
  }

  const data = overview.data!;

  return (
    <div className="flex flex-col gap-5 sm:gap-6">
      <div className="grid grid-cols-3 gap-3">
        <StatCard icon={<Hash size={14} strokeWidth={2} />} label="Запросов">
          {fmtCount(data.totalCount)}
        </StatCard>
        <StatCard icon={<Clock size={14} strokeWidth={2} />} label="Суммарно">
          {fmtDuration(data.totalDuration)}
        </StatCard>
        <StatCard icon={<Gauge size={14} strokeWidth={2} />} label="Среднее">
          {fmtDuration(data.avgDuration)}
        </StatCard>
      </div>

      <div className="flex flex-col gap-3">
        <div className="flex items-center gap-2 text-fg">
          <Activity size={16} strokeWidth={2} className="text-muted" />
          <h2 className="text-sm font-semibold">Эндпоинты по нагрузке</h2>
        </div>
        {data.endpoints.length === 0 ? (
          <Card className="grid place-items-center p-8 text-center text-sm text-muted">Пока нет запросов</Card>
        ) : (
          <EndpointTable rows={data.endpoints} onPick={setEndpoint} />
        )}
      </div>

      <UsersSection onPick={setUserId} />

      {endpoint ? (
        <Modal onClose={() => setEndpoint(null)}>
          <EndpointDrill endpoint={endpoint} onClose={() => setEndpoint(null)} />
        </Modal>
      ) : null}
      {userId != null ? (
        <Modal onClose={() => setUserId(null)}>
          <UserDrill userId={userId} onClose={() => setUserId(null)} />
        </Modal>
      ) : null}

      {isOwner ? (
        <div className="flex flex-col items-end gap-1.5">
          <Button variant="ghost" size="sm" loading={wipe.isPending} onClick={() => wipe.mutate()}>
            <Trash2 size={14} strokeWidth={2} />
            Сбросить статистику
          </Button>
          {wipe.isError ? (
            <span className="text-[10px] text-lose">{errorMessage(wipe.error, 'Не удалось сбросить')}</span>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
