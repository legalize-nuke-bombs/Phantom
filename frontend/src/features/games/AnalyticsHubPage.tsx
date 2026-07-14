// Analytics hub (route: /analytics) — a moderator-only lobby that routes to the two dashboards:
// the games house numbers and the API request metrics. Same tile pattern as the games lobby.

import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { Activity, ArrowUpRight, BarChart3, Gamepad2 } from 'lucide-react';

import { useAuth } from '@/shared/auth/AuthContext';
import { useMyCapabilities } from '@/shared/lib/roles';
import Card from '@/shared/ui/Card';
import Spinner from '@/shared/ui/Spinner';

interface Tile {
  to: string;
  icon: ReactNode;
  name: string;
  tagline: string;
}

const TILES: ReadonlyArray<Tile> = [
  {
    to: '/analytics/games',
    icon: <Gamepad2 size={28} strokeWidth={1.75} />,
    name: 'Аналитика игр',
    tagline: 'Ставки, прибыль и RTP по играм',
  },
  {
    to: '/analytics/api',
    icon: <Activity size={28} strokeWidth={1.75} />,
    name: 'Метрики API',
    tagline: 'Нагрузка по эндпоинтам и пользователям',
  },
];

function TileLink({ to, icon, name, tagline }: Tile) {
  return (
    <Link
      to={to}
      className="group relative flex items-center gap-4 overflow-hidden rounded-xl border border-edge bg-panel p-4 transition-colors hover:border-ton/50 hover:bg-panel-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ton/60"
    >
      <div
        aria-hidden
        className="pointer-events-none absolute -right-10 -top-12 h-32 w-32 rounded-full bg-ton/10 opacity-60 blur-2xl transition-opacity duration-300 group-hover:opacity-100"
      />
      <span
        aria-hidden
        className="relative grid size-14 shrink-0 place-items-center rounded-xl border border-edge bg-panel-2 text-fg transition-transform duration-300 group-hover:-translate-y-0.5 group-hover:scale-105"
      >
        {icon}
      </span>
      <div className="relative min-w-0 flex-1">
        <p className="truncate text-base font-semibold tracking-tight text-fg">{name}</p>
        <p className="truncate text-sm text-muted">{tagline}</p>
      </div>
      <ArrowUpRight
        size={18}
        className="relative shrink-0 text-muted transition-colors group-hover:text-ton"
      />
    </Link>
  );
}

function NoAccess() {
  return (
    <div className="mx-auto w-full max-w-lg">
      <Card className="grid place-items-center p-10 text-center">
        <div className="max-w-sm">
          <span className="mx-auto mb-4 grid size-12 place-items-center rounded-xl border border-edge bg-panel-2 text-lose">
            <BarChart3 size={24} strokeWidth={2} />
          </span>
          <h1 className="text-lg font-semibold text-fg">Недостаточно прав</h1>
          <p className="mt-1.5 text-sm text-muted">Аналитика доступна только модераторам платформы.</p>
        </div>
      </Card>
    </div>
  );
}

export default function AnalyticsHubPage() {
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
      <div className="flex items-center gap-3">
        <span className="grid size-11 place-items-center rounded-xl border border-edge bg-panel-2 text-fg">
          <BarChart3 size={22} strokeWidth={2} />
        </span>
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-fg sm:text-2xl">Аналитика</h1>
          <p className="text-sm text-muted">Выберите раздел</p>
        </div>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        {TILES.map((tile) => (
          <TileLink key={tile.to} {...tile} />
        ))}
      </div>
    </div>
  );
}
