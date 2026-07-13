import { Link } from 'react-router-dom';
import clsx from 'clsx';
import type { LevelName, ShortUser, User } from '@/shared/types';
import { usePresence } from '@/shared/presence/usePresence';
import RankBadge from '@/shared/ui/RankBadge';

interface UserChipProps {
  /** Either the short or full user shape — both carry id + displayName. */
  user: ShortUser | User;
  /**
   * The user's rank, supplied by the caller (e.g. from useExperienceBatch +
   * levelFor). null/undefined renders the fallback glyph on the badge.
   */
  level?: LevelName | null;
  /** Avatar diameter in px. Defaults to 24 — compact for inline use in lists/feeds. */
  size?: number;
  /** Link the avatar + name to the user's profile. Defaults to true. */
  link?: boolean;
  /**
   * Explicit presence. When given (e.g. from a batch usePresence in a member list) it's used
   * directly. When omitted and `presence` is on (default), the chip auto-loads its OWN presence
   * — so a dot shows up everywhere a user is rendered, exactly like the rank badge, with no
   * caller wiring.
   */
  online?: boolean;
  /** Opt a chip out of the presence dot entirely (default: show it). */
  presence?: boolean;
  className?: string;
}

/**
 * THE standard way to render a user inline anywhere — feeds, lists, chat, game
 * rows. Avatar (RankBadge) + display name + presence dot, optionally linked to /u/{id}.
 */
export default function UserChip({
  user,
  level,
  size = 24,
  link = true,
  online,
  presence = true,
  className,
}: UserChipProps) {
  // Auto-load presence only when opted in (default) AND the caller didn't already pass it
  // (a batch in a big list is cheaper — those pass `online` and this query stays disabled).
  const wantAuto = presence && online === undefined;
  const auto = usePresence(wantAuto ? [user.id] : []);
  const dotOnline = online !== undefined ? online : wantAuto ? auto.by.get(user.id)?.online : undefined;

  const dot = Math.max(9, Math.round(size * 0.32));
  const badge = (
    <span className="relative inline-flex shrink-0">
      <RankBadge level={level} size={size} />
      {dotOnline !== undefined ? (
        <span
          aria-label={dotOnline ? 'в сети' : 'не в сети'}
          className={clsx(
            'absolute bottom-0 right-0 rounded-full ring-2 ring-panel',
            dotOnline ? 'bg-win' : 'bg-muted',
          )}
          style={{ width: dot, height: dot }}
        />
      ) : null}
    </span>
  );
  const name = <span className="truncate">{user.displayName}</span>;

  if (link === false) {
    return (
      <span className={clsx('inline-flex min-w-0 items-center gap-2 text-fg', className)}>
        {badge}
        {name}
      </span>
    );
  }

  return (
    <Link
      to={`/u/${user.id}`}
      className={clsx('group inline-flex min-w-0 items-center gap-2', className)}
    >
      {badge}
      <span className="truncate text-muted transition-colors group-hover:text-fg">
        {user.displayName}
      </span>
    </Link>
  );
}
