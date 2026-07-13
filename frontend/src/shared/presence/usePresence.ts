// Presence hook — online/offline + last-seen for a set of users. Poll-based on purpose:
// the backend does NOT broadcast presence changes (a connect/disconnect storm in the
// global chat would be brutal), so there's no realtime frame to ride. We refetch on a
// modest interval and hand callers a lookup by user id.

import { useQuery } from '@tanstack/react-query';
import { api } from '@/shared/api/client';
import type { Presence } from '@/shared/types';

/** Stable key regardless of id order, so the same set of users shares one cache entry. */
export function presenceKey(ids: number[]) {
  return ['presence', [...ids].sort((a, b) => a - b)] as const;
}

const REFRESH_MS = 30_000;

/**
 * Batch presence for `ids`. Returns the raw query plus a `by` map (id → Presence) for easy
 * per-user lookup. Disabled for an empty id set. Backend caps a request at 1000 ids.
 */
export function usePresence(ids: number[]) {
  const query = useQuery({
    queryKey: presenceKey(ids),
    queryFn: () => api.get<Presence[]>(`/presence?ids=${ids.join(',')}`),
    enabled: ids.length > 0,
    refetchInterval: REFRESH_MS,
    staleTime: REFRESH_MS / 2,
  });

  const by = new Map<number, Presence>();
  for (const p of query.data ?? []) by.set(p.id, p);

  return { ...query, by };
}
