// API metrics dashboard (route: /analytics/api) — moderator-only. Thin page shell: back link,
// header, access gate; the content is ApiMetricsPanel.

import { Activity } from 'lucide-react';

import { useAuth } from '@/shared/auth/AuthContext';
import { useMyCapabilities } from '@/shared/lib/roles';
import Card from '@/shared/ui/Card';
import PageBack from '@/shared/ui/PageBack';
import Spinner from '@/shared/ui/Spinner';
import ApiMetricsPanel from './ApiMetricsPanel';

function NoAccess() {
  return (
    <div className="mx-auto w-full max-w-lg">
      <Card className="grid place-items-center p-10 text-center">
        <div className="max-w-sm">
          <span className="mx-auto mb-4 grid size-12 place-items-center rounded-xl border border-edge bg-panel-2 text-lose">
            <Activity size={24} strokeWidth={2} />
          </span>
          <h1 className="text-lg font-semibold text-fg">Недостаточно прав</h1>
          <p className="mt-1.5 text-sm text-muted">Метрики доступны только модераторам платформы.</p>
        </div>
      </Card>
    </div>
  );
}

export default function ApiMetricsPage() {
  const { loading } = useAuth();
  const { isChatModerator } = useMyCapabilities();

  if (loading) {
    return (
      <div className="grid min-h-[40vh] place-items-center">
        <Spinner size={32} />
      </div>
    );
  }
  if (!isChatModerator) return <NoAccess />;

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 sm:gap-6">
      <PageBack to="/analytics" label="К аналитике" />
      <div className="flex items-center gap-3">
        <span className="grid size-11 place-items-center rounded-xl border border-edge bg-panel-2 text-fg">
          <Activity size={22} strokeWidth={2} />
        </span>
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-fg sm:text-2xl">Метрики API</h1>
          <p className="text-sm text-muted">Нагрузка по эндпоинтам и пользователям</p>
        </div>
      </div>
      <ApiMetricsPanel />
    </div>
  );
}
