// Reusable chat room — windowed history (load older up top), live messages (merged into
// the TanStack cache by the RealtimeProvider as MESSAGE_RECEIVED arrives), and a composer.
// Everything keys off chatId, so the same component serves the global chat now and 1:1 /
// group chats later.

import { useEffect, useLayoutEffect, useMemo, useRef } from 'react';
import { MessagesSquare } from 'lucide-react';
import clsx from 'clsx';

import { useAuth } from '@/shared/auth/AuthContext';
import { errorMessage } from '@/shared/api/errors';
import { useAmIBlocked, useIsBlocked } from '@/shared/chat/blacklist';
import { otherMembers, useChatDetail } from '@/shared/chat/chats';
import { GLOBAL_CHAT_ID, useChatMessages, useSendMessage } from '@/shared/chat/useChat';
import { useReadChat } from '@/shared/chat/useReactions';
import { usePresence } from '@/shared/presence/usePresence';
import { markBucketRead, useUnreadCount } from '@/shared/realtime/badges';
import { useConsumesNotifications } from '@/shared/realtime/activeViews';
import { bucketFor } from '@/shared/realtime/store';
import { levelFor, useExperienceBatch } from '@/shared/lib/experience';
import { useFeatureGate } from '@/shared/lib/levelFeatures';
import { formatTime, fromEpoch } from '@/shared/lib/time';
import Button from '@/shared/ui/Button';
import Spinner from '@/shared/ui/Spinner';
import Composer from './Composer';
import MessageBubble from './MessageBubble';

// Local "Сегодня / Вчера / <date>" labeller — formatTime has no relative-day style, so
// we day-bucket here. Comparing local midnights (not raw epoch diffs) keeps the boundary
// on the user's calendar day regardless of how many hours apart two messages are.
function dayLabel(seconds: number, now: Date): string {
  const date = fromEpoch(seconds);
  const startOf = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
  const days = Math.round((startOf(now) - startOf(date)) / 86_400_000);
  if (days === 0) return 'Сегодня';
  if (days === 1) return 'Вчера';
  return formatTime(seconds, 'date');
}

// Two timestamps fall on the same calendar day? (drives the day-divider breaks)
function sameDay(a: number, b: number): boolean {
  const x = fromEpoch(a);
  const y = fromEpoch(b);
  return (
    x.getFullYear() === y.getFullYear() &&
    x.getMonth() === y.getMonth() &&
    x.getDate() === y.getDate()
  );
}

export default function ChatRoom({ chatId }: { chatId: string }) {
  const { user } = useAuth();
  const query = useChatMessages(chatId);
  const send = useSendMessage(chatId);
  // Sending is feature-gated by the backend in every chat, but we only SHOW the lock in the
  // GLOBAL chat (the public square — you earn the rank to talk there). In a group chat you
  // were added to, the composer stays open; the gating users care about is creating chats /
  // adding members, handled on those actions. The Composer also lock-gates on a chat ban
  // (which blocks sending in every chat); we pass this feature-lock flag and it combines.
  const composerLocked = useFeatureGate('SEND_MESSAGE').locked && chatId === GLOBAL_CHAT_ID;

  // P2 only: a block in EITHER direction forbids writing here. We need the chat to find the
  // other participant, then probe both directions. For non-P2 chats `otherId` stays undefined,
  // so both probes idle and `blockedReason` is null — the composer behaves as before. My own
  // block (i-blocked) is shown first since I can lift it; otherwise theirs (blocked-me).
  const chat = useChatDetail(chatId).data;
  const otherId =
    chat?.type === 'P2' && user ? otherMembers(chat, user.id)[0]?.user.id : undefined;
  const iBlocked = useIsBlocked(otherId).data != null;
  const theyBlockedMe = useAmIBlocked(otherId).data != null;
  const blockedReason: 'i-blocked' | 'blocked-me' | null = iBlocked
    ? 'i-blocked'
    : theyBlockedMe
      ? 'blocked-me'
      : null;

  const scrollRef = useRef<HTMLDivElement>(null);

  // Oldest → newest for display (the API and cache hold newest-first).
  const messages = useMemo(
    () => (query.data?.pages.flat() ?? []).slice().reverse(),
    [query.data],
  );

  // Rank-ghost avatars: batch the senders' levels (privacy-hidden users fall back to ◇).
  const senderIds = useMemo(() => [...new Set(messages.map((m) => m.user.id))], [messages]);
  const { data: levels } = useExperienceBatch(senderIds);
  const presence = usePresence(senderIds);

  // Precompute display grouping once per message change (keeps the map() below pure and
  // calls `new Date()` once, not per row): a divider when the calendar day changes, and
  // a run-start when the sender changes from the previous message.
  const rows = useMemo(() => {
    const now = new Date();
    return messages.map((m, i) => {
      const prev = i > 0 ? messages[i - 1] : null;
      const divider =
        !prev || !sameDay(prev.timestamp, m.timestamp) ? dayLabel(m.timestamp, now) : null;
      return {
        message: m,
        divider,
        // First of a sender-run: a fresh sender, or the first row after a day divider
        // (a divider visually splits the column, so the next message re-shows its header).
        runStart: !prev || prev.user.id !== m.user.id || divider !== null,
      };
    });
  }, [messages]);

  // Stick to the bottom when the newest message changes (first load + new arrivals).
  // Loading older history leaves the newest id unchanged, so the view isn't yanked down.
  const newestId = messages.length ? messages[messages.length - 1].id : undefined;
  useEffect(() => {
    const el = scrollRef.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [newestId]);

  // Pagination scroll-anchor: "Загрузить ещё" prepends older messages, growing the list
  // UPWARD. Without compensation the container keeps its old scrollTop, so the content
  // visibly jumps. Snapshot the geometry right before fetching, then after the prepend
  // lands offset scrollTop by exactly the height that was added — the viewport stays put.
  // Loading older leaves newestId unchanged, so the bottom-stick effect above stays out.
  const olderAnchor = useRef<{ height: number; top: number } | null>(null);
  function loadOlder() {
    const el = scrollRef.current;
    if (el) olderAnchor.current = { height: el.scrollHeight, top: el.scrollTop };
    void query.fetchNextPage();
  }
  useLayoutEffect(() => {
    const el = scrollRef.current;
    const anchor = olderAnchor.current;
    if (!el || !anchor) return;
    olderAnchor.current = null;
    // Restore the viewport so the prepended history doesn't shove the row. Chrome has the
    // new scrollHeight committed by this synchronous (pre-paint) write, so one pass holds.
    // Safari commits the prepended height a beat later and ignored that first write — hence
    // the jump that stayed on Safari. Re-applying on the next frame catches Safari's late
    // layout; in Chrome scrollHeight is already final, so the second write is a no-op.
    const restore = () => {
      el.scrollTop = el.scrollHeight - anchor.height + anchor.top;
    };
    restore();
    requestAnimationFrame(restore);
  }, [messages]);

  // Viewing a chat = reading it: clear its unread bucket on open and as new messages
  // land, so this chat's sidebar badge stays at 0 while it's open.
  const chatBucket = `chat:${chatId}`;
  const unreadHere = useUnreadCount(chatBucket);
  useEffect(() => {
    if (unreadHere > 0) void markBucketRead(chatBucket);
  }, [unreadHere, chatBucket]);

  // While this chat is open it IS being read: a LIVE notification for THIS chat is marked read
  // on arrival by the RealtimeProvider (it consults this registry), so it never badges or
  // flickers here. The effect above drains whatever accumulated before we opened it.
  useConsumesNotifications((env) => bucketFor(env) === chatBucket);

  // Opening a chat = reading everything in it: mark the whole chat read on open and whenever a
  // new message lands (keyed off newestId, so an invalidate-driven refetch of the same messages
  // doesn't retrigger it — no loop). Skips the public/favorites chats (the backend skips them
  // too). One call, no id bookkeeping.
  const readChat = useReadChat(chatId);
  useEffect(() => {
    if (chatId === GLOBAL_CHAT_ID || chat?.type === 'FAVORITES') return;
    readChat.mutate();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [newestId, chatId, chat?.type]);

  if (query.isLoading) {
    return (
      <div className="grid h-full place-items-center rounded-xl border border-edge bg-panel">
        <Spinner size={28} />
      </div>
    );
  }
  if (query.isError) {
    return (
      <div className="grid h-full place-items-center rounded-xl border border-edge bg-panel px-6 text-center">
        <p className="text-sm text-lose">{errorMessage(query.error, 'Не удалось загрузить чат')}</p>
      </div>
    );
  }

  return (
    <div className="flex h-full flex-col overflow-hidden rounded-xl border border-edge bg-panel">
      <div ref={scrollRef} className="flex-1 overflow-y-auto px-3 py-3">
        {query.hasNextPage ? (
          <div className="flex justify-center pb-3">
            <Button
              variant="ghost"
              size="sm"
              loading={query.isFetchingNextPage}
              onClick={loadOlder}
            >
              Загрузить ещё
            </Button>
          </div>
        ) : null}

        {messages.length === 0 ? (
          <div className="flex h-full flex-col items-center justify-center gap-2 text-center">
            <MessagesSquare size={26} className="text-muted" />
            <p className="text-sm text-muted">Сообщений пока нет — будьте первым</p>
          </div>
        ) : (
          // Spacing lives on each row (not a uniform list gap) so a run reads as one
          // tight cluster: small gap inside a run, a roomier gap when the sender changes.
          <ul className="flex flex-col">
            {rows.map(({ message: m, divider, runStart }, i) => (
              <li key={m.id} className={clsx(i > 0 && (runStart ? 'mt-3' : 'mt-0.5'))}>
                {divider ? (
                  <div className="flex justify-center py-2">
                    <span className="rounded-full bg-panel-2 px-2.5 py-0.5 text-[11px] text-muted">
                      {divider}
                    </span>
                  </div>
                ) : null}
                <MessageBubble
                  message={m}
                  chatId={chatId}
                  myId={user?.id}
                  own={m.user.id === user?.id}
                  level={levelFor(levels, m.user.id)}
                  showHeader={runStart}
                  showViews={chat?.type === 'GROUP'}
                  online={presence.by.get(m.user.id)?.online}
                  receipt={chat?.type === 'P2' && m.user.id === user?.id}
                />
              </li>
            ))}
          </ul>
        )}
      </div>

      {/* Composer owns the input, attachments (upload / disk picker), and the ban +
          feature-lock + blacklist banners. We pass the global-only feature lock (combined with
          the chat-ban gate internally) and the P2 block reason (null in any non-P2 chat). */}
      <Composer send={send} locked={composerLocked} blockedReason={blockedReason} />
    </div>
  );
}
