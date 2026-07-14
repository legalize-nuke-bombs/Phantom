// Presentational message row for ChatRoom. Pure view — all data/behaviour stays in
// ChatRoom; this only decides how a single message looks given its grouping flags.
//
// Grouping: a "run" is consecutive messages from the same sender. The avatar + name
// render only on the run's first message (`showHeader`); later rows omit them but keep
// the avatar gutter reserved (AVATAR + gap) so bubbles stay aligned under the header.
//
// Actions (reactions + delete) hang off a Telegram-style popover (MessageActionsMenu),
// opened by right-click (desktop) or long-press (touch). Reaction state comes from the
// server: `message.myReaction` is MY reaction (survives reload); tapping an emoji toggles
// it via the mutations, which invalidate the chat so the counts + my highlight refresh.
// Delete: a message may be deleted by its own author (any chat) or, in the GLOBAL chat only,
// by a chat-moderator when the author isn't themselves a moderator — mirrored from the backend.

import { useRef, useState } from 'react';
import type { PointerEvent as ReactPointerEvent } from 'react';
import { Link } from 'react-router-dom';
import { Check, CheckCheck, Eye } from 'lucide-react';
import clsx from 'clsx';

import { errorMessage } from '@/shared/api/errors';
import { GLOBAL_CHAT_ID, useDeleteMessage } from '@/shared/chat/useChat';
import { usePostReaction, useDeleteReaction } from '@/shared/chat/useReactions';
import { useFeatureGate } from '@/shared/lib/levelFeatures';
import { capabilitiesOf, useMyCapabilities, useRoles } from '@/shared/lib/roles';
import { formatTime } from '@/shared/lib/time';
import type { ChatMessage } from '@/shared/realtime/types';
import type { LevelName } from '@/shared/types';
import RankBadge from '@/shared/ui/RankBadge';

import AttachmentView from './AttachmentView';
import MessageActionsMenu, { type MenuAnchor } from './MessageActionsMenu';
import { AnimatedEmoji, emojiOnlyCount, splitEmojis } from './AnimatedEmoji';
import MessageMarkdown from './Markdown';

const AVATAR = 32; // RankBadge diameter; also the gutter reserved for grouped rows.

const LONG_PRESS_MS = 480;
const LONG_PRESS_SLOP = 10;

export default function MessageBubble({
  message,
  chatId,
  myId,
  own,
  level,
  showHeader,
  showViews,
  online,
  receipt,
}: {
  message: ChatMessage;
  chatId: string;
  myId: number | undefined;
  own: boolean;
  level: LevelName | null;
  showHeader: boolean;
  // Whether to render the view counter. False in the public/global chat (plain views aren't
  // tracked there), true in private chats — where views always exist, so it shows even at 0.
  showViews: boolean;
  // Author's presence: green dot on the avatar (undefined → no dot).
  online?: boolean;
  // P2 read-receipt: for MY own messages in a 1:1 chat, ✓ (delivered) / ✓✓ (read by the other
  // side, i.e. their view exists). undefined/false → no receipt.
  receipt?: boolean;
}) {
  const del = useDeleteMessage(chatId);
  const postReaction = usePostReaction(chatId);
  const deleteReaction = useDeleteReaction(chatId);

  const [anchor, setAnchor] = useState<MenuAnchor | null>(null);
  const open = anchor != null;

  const pressTimer = useRef<number | null>(null);
  const pressStart = useRef<{ x: number; y: number } | null>(null);

  const myCaps = useMyCapabilities();
  const { data: roles } = useRoles();
  const authorIsModerator = capabilitiesOf(roles, message.user.role).isChatModerator;

  const canDelete =
    (myId != null && message.user.id === myId) ||
    (chatId === GLOBAL_CHAT_ID && myCaps.isChatModerator && !authorIsModerator);

  // Reactions are gated exactly like sending a message — the backend requires the SEND_MESSAGE
  // feature (unlocked at Echo) for a reaction too — so mirror that gate on the front instead of
  // letting an under-ranked user tap into a 403. A signed-in but under-ranked member sees a lock
  // hint in the actions menu (reactionLocked); a signed-out viewer sees no reaction UI at all.
  const reactionGate = useFeatureGate('SEND_MESSAGE');
  const canReact = myId != null && !reactionGate.locked;
  const reactionLocked = myId != null && reactionGate.locked;

  const hasText = message.content.trim() !== '';
  const emojiCount = hasText ? emojiOnlyCount(message.content) : 0;
  const bigEmoji = emojiCount >= 1 && emojiCount <= 3;

  const reactionError = postReaction.error ?? deleteReaction.error;

  function closeMenu() {
    setAnchor(null);
  }

  function onConfirmDelete() {
    del.mutate(message.id, { onSuccess: closeMenu });
  }

  // Toggle my reaction off the server-tracked state: tapping the one I already have clears it,
  // any other sets it. The mutations invalidate the chat, so `message.myReaction` + counts
  // refresh (and survive reload).
  function handleReact(emoji: string) {
    if (message.myReaction === emoji) {
      deleteReaction.mutate(message.id);
    } else {
      postReaction.mutate({ messageId: message.id, reaction: emoji });
    }
    closeMenu();
  }

  // Open the popover when there's anything to show: the reaction grid, the delete action, or the
  // "reactions unlock at Echo" lock hint for an under-ranked member.
  const actionable = canReact || canDelete || reactionLocked;

  function onContextMenu(e: React.MouseEvent) {
    if (!actionable) return;
    e.preventDefault();
    setAnchor({ side: 'top' });
  }

  function clearPress() {
    if (pressTimer.current != null) {
      window.clearTimeout(pressTimer.current);
      pressTimer.current = null;
    }
    pressStart.current = null;
  }

  function onPointerDown(e: ReactPointerEvent) {
    if (!actionable || e.pointerType !== 'touch') return;
    pressStart.current = { x: e.clientX, y: e.clientY };
    pressTimer.current = window.setTimeout(() => {
      pressTimer.current = null;
      setAnchor({ side: 'top' });
    }, LONG_PRESS_MS);
  }

  function onPointerMove(e: ReactPointerEvent) {
    const start = pressStart.current;
    if (start == null) return;
    if (Math.abs(e.clientX - start.x) > LONG_PRESS_SLOP || Math.abs(e.clientY - start.y) > LONG_PRESS_SLOP) {
      clearPress();
    }
  }

  return (
    <div className="flex gap-2.5">
      {showHeader ? (
        <Link to={`/u/${message.user.id}`} className="relative mt-0.5 shrink-0 self-start">
          <RankBadge level={level} size={AVATAR} />
          {online !== undefined ? (
            <span
              aria-label={online ? 'в сети' : 'не в сети'}
              className={clsx(
                'absolute bottom-0 right-0 size-3 rounded-full ring-2 ring-panel',
                online ? 'bg-win' : 'bg-muted',
              )}
            />
          ) : null}
        </Link>
      ) : (
        <span aria-hidden className="shrink-0" style={{ width: AVATAR }} />
      )}

      <div className="flex min-w-0 max-w-[40rem] flex-col">
        {showHeader ? (
          <Link
            to={`/u/${message.user.id}`}
            className="mb-0.5 truncate px-1 text-xs font-medium text-muted hover:underline"
          >
            {message.user.displayName}
          </Link>
        ) : null}

        <div className="flex items-end gap-1">
          <div
            className="relative flex min-w-0 flex-col gap-1"
            onContextMenu={actionable ? onContextMenu : undefined}
            onPointerDown={actionable ? onPointerDown : undefined}
            onPointerMove={actionable ? onPointerMove : undefined}
            onPointerUp={actionable ? clearPress : undefined}
            onPointerCancel={actionable ? clearPress : undefined}
            style={actionable ? { WebkitTouchCallout: 'none' } : undefined}
          >
            {hasText ? (
              bigEmoji ? (
                <div className="px-1 pb-0.5">
                  <div className="flex flex-wrap items-center gap-1">
                    {splitEmojis(message.content).map((e, i) => (
                      <AnimatedEmoji key={`${e}-${i}`} emoji={e} size={emojiCount === 1 ? 80 : 48} />
                    ))}
                  </div>
                  <ReactionBar reactions={message.reactions} myReaction={message.myReaction} canReact={canReact} onReact={handleReact} />
                  <MessageMeta timestamp={message.timestamp} views={message.views} showViews={showViews} receipt={receipt} />
                </div>
              ) : (
                <div
                  className={clsx(
                    'w-fit max-w-full rounded-2xl px-3 py-2',
                    own ? 'bg-ton-deep/15 text-fg' : 'bg-panel-2 text-fg',
                  )}
                >
                  <MessageMarkdown content={message.content} />
                  <ReactionBar reactions={message.reactions} myReaction={message.myReaction} canReact={canReact} onReact={handleReact} />
                  <MessageMeta timestamp={message.timestamp} views={message.views} showViews={showViews} receipt={receipt} />
                </div>
              )
            ) : null}

            {message.attachment ? (
              <div className="flex flex-col">
                <AttachmentView
                  file={message.attachment}
                  time={!hasText ? formatTime(message.timestamp, 'time') : undefined}
                />
              </div>
            ) : null}

            {!hasText ? (
              <ReactionBar reactions={message.reactions} myReaction={message.myReaction} canReact={canReact} onReact={handleReact} />
            ) : null}

            {open ? (
              <MessageActionsMenu
                anchor={anchor}
                onClose={closeMenu}
                canReact={canReact}
                reactionLocked={reactionLocked}
                reactionUnlockLevel={reactionGate.unlockLevel}
                myReaction={message.myReaction}
                onReact={handleReact}
                canDelete={canDelete}
                onDelete={onConfirmDelete}
                deleting={del.isPending}
              />
            ) : null}
          </div>
        </div>

        {reactionError ? (
          <span className="mt-0.5 px-1 text-[10px] text-lose">
            {errorMessage(reactionError, 'Не удалось поставить реакцию')}
          </span>
        ) : null}

        {del.isError ? (
          <span className="mt-0.5 px-1 text-[10px] text-lose">
            {errorMessage(del.error, 'Не удалось удалить')}
          </span>
        ) : null}
      </div>
    </div>
  );
}

/** Timestamp + view count under a message. The counter renders only when `showViews` (private
 *  chats) — and then always, even at 0, so the row doesn't jump when the first view lands. */
function MessageMeta({
  timestamp,
  views,
  showViews,
  receipt,
}: {
  timestamp: number;
  views: number;
  showViews: boolean;
  receipt?: boolean;
}) {
  return (
    <span className="mt-0.5 flex items-center justify-end gap-1.5 text-[10px] leading-none text-muted">
      <span>{formatTime(timestamp, 'time')}</span>
      {showViews ? (
        <span className="inline-flex items-center gap-0.5">
          <Eye size={11} strokeWidth={2} />
          {views}
        </span>
      ) : null}
      {receipt ? (
        // views counts the author's own auto-view as 1; ≥2 means the other side has read it.
        views >= 2 ? (
          <CheckCheck size={13} strokeWidth={2} className="text-ton" aria-label="прочитано" />
        ) : (
          <Check size={13} strokeWidth={2} aria-label="доставлено" />
        )
      ) : null}
    </span>
  );
}

/** Telegram-style reaction pills, rendered INSIDE the bubble at the bottom. The reaction I
 *  picked gets a solid accent fill (unmistakably "on"); the rest stay faint. Tap toggles mine. */
function ReactionBar({
  reactions,
  myReaction,
  canReact,
  onReact,
}: {
  reactions: ChatMessage['reactions'];
  myReaction: string | null;
  canReact: boolean;
  onReact: (emoji: string) => void;
}) {
  // Reactions come straight from the server, so a direct API caller could inject junk (the
  // picker only ever sends real emoji, but the endpoint can't assume that). Render only entries
  // that actually contain an emoji — anything else is dropped, so a bogus reaction can never
  // break the row. The backend also bounds the string to 2 chars, so nothing huge gets here.
  //
  // Then order them DETERMINISTICALLY (the backend aggregates with a bare GROUP BY, so its row
  // order isn't stable across fetches): most-reacted first, ties broken by codepoint. So the
  // pills look identical the instant you tap one and after a reload — no shuffling.
  const shown = reactions
    .filter((r) => /\p{Extended_Pictographic}/u.test(r.reaction))
    .sort((a, b) => b.count - a.count || (a.reaction < b.reaction ? -1 : a.reaction > b.reaction ? 1 : 0));
  if (shown.length === 0) return null;
  return (
    <div className="mt-1.5 flex flex-wrap gap-1">
      {shown.map((r) => {
        const mine = myReaction === r.reaction;
        return (
          <button
            key={r.reaction}
            type="button"
            onClick={canReact ? () => onReact(r.reaction) : undefined}
            disabled={!canReact}
            className={clsx(
              'flex items-center gap-1 rounded-full py-0.5 pl-1 pr-1.5 text-xs font-semibold tabular-nums transition-colors',
              mine ? 'bg-ton text-white' : 'bg-white/10 text-fg hover:bg-white/20',
              !canReact && 'cursor-default',
            )}
          >
            <AnimatedEmoji emoji={r.reaction} size={16} />
            <span>{r.count}</span>
          </button>
        );
      })}
    </div>
  );
}
