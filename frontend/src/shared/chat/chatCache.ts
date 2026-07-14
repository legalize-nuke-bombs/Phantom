// Chat message cache helpers — shared between the chat hooks (read/scroll/send) and the
// RealtimeProvider (live MESSAGE_RECEIVED / MESSAGE_DELETED). History lives in a TanStack
// useInfiniteQuery (server is the source of truth, we hold a scrolling window); live
// frames are merged straight into that cache, deduped by message id.
//
// Page order mirrors the backend: GET /api/chat/messages returns newest-first (DESC by
// id), and page 0 is the newest page. So a freshly-arrived message prepends to page 0.

import type { InfiniteData, QueryClient } from '@tanstack/react-query';
import type { ChatMessage, ReactionCount } from '@/shared/realtime/types';

export type ChatPages = InfiniteData<ChatMessage[], number | undefined>;

/** Query key for one chat's message history. chatId is the string id (global = the nil-UUID). */
export function chatMessagesKey(chatId: string) {
  return ['chat', chatId, 'messages'] as const;
}

/** Replace one message (by id) across the paged cache via `fn`, sharing untouched pages/rows.
 *  A no-op `fn` (returns the same object) leaves the cache reference-identical, so React skips
 *  the re-render. Returns `old` unchanged when the chat isn't loaded or the id isn't present. */
function patchMessageById(
  old: ChatPages | undefined,
  messageId: number,
  fn: (m: ChatMessage) => ChatMessage,
): ChatPages | undefined {
  if (!old) return old;
  let touched = false;
  const pages = old.pages.map((page) => {
    const idx = page.findIndex((m) => m.id === messageId);
    if (idx === -1) return page;
    const next = fn(page[idx]);
    if (next === page[idx]) return page;
    touched = true;
    const copy = page.slice();
    copy[idx] = next;
    return copy;
  });
  return touched ? { ...old, pages } : old;
}

/** Apply a signed delta to one emoji's count, immutably: create the bucket when it first appears,
 *  drop it when it hits zero, and leave the list untouched for a no-op. */
function adjustReactions(
  list: ReactionCount[],
  emoji: string | null,
  delta: number,
): ReactionCount[] {
  if (emoji == null || delta === 0) return list;
  const idx = list.findIndex((r) => r.reaction === emoji);
  if (idx === -1) {
    return delta > 0 ? [...list, { reaction: emoji, count: delta }] : list;
  }
  const count = list[idx].count + delta;
  if (count <= 0) return list.filter((_, i) => i !== idx);
  const copy = list.slice();
  copy[idx] = { reaction: emoji, count };
  return copy;
}

/** The subset of a VIEWING payload that drives a cache patch (the real payload satisfies it, and
 *  an optimistic self-action can be built to match). */
export interface ViewingDelta {
  messageId: number;
  chatId: string;
  reaction: string | null;
  previousReaction: string | null;
  created: boolean;
  user: { id: number };
}

/**
 * Apply a VIEWING frame to the chat cache as an exact delta — NO refetch. `created` means a brand
 * new viewer (views + 1); a changed reaction moves one count from the old emoji to the new; and if
 * the row is MINE, my highlight follows. This is a delta, not idempotent on its own — the caller
 * (RealtimeProvider) applies each notification id at most once and skips the echo of my own
 * reaction (already shown optimistically), so counts stay exact.
 */
export function applyViewing(qc: QueryClient, delta: ViewingDelta, myId: number | undefined): void {
  qc.setQueryData<ChatPages>(chatMessagesKey(delta.chatId), (old) =>
    patchMessageById(old, delta.messageId, (msg) => {
      const views = msg.views + (delta.created ? 1 : 0);
      let reactions = msg.reactions;
      if (delta.previousReaction !== delta.reaction) {
        reactions = adjustReactions(reactions, delta.previousReaction, -1);
        reactions = adjustReactions(reactions, delta.reaction, +1);
      }
      const myReaction = delta.user.id === myId ? delta.reaction : msg.myReaction;
      if (views === msg.views && reactions === msg.reactions && myReaction === msg.myReaction) {
        return msg; // nothing changed — keep the reference so React doesn't re-render
      }
      return { ...msg, views, reactions, myReaction };
    }),
  );
}

/**
 * Optimistically reflect MY reaction toggle before the server round-trips: move my highlight and
 * the count immediately (`reaction` = the emoji, or null to clear). Returns the pre-change cache
 * so the mutation can roll back on error. RealtimeProvider skips the VIEWING echo of my own
 * reaction, so this stays the source of truth until the next full refetch.
 */
export function optimisticMyReaction(
  qc: QueryClient,
  chatId: string,
  messageId: number,
  reaction: string | null,
): ChatPages | undefined {
  const snapshot = qc.getQueryData<ChatPages>(chatMessagesKey(chatId));
  qc.setQueryData<ChatPages>(chatMessagesKey(chatId), (old) =>
    patchMessageById(old, messageId, (msg) => {
      if (msg.myReaction === reaction) return msg;
      let reactions = adjustReactions(msg.reactions, msg.myReaction, -1);
      reactions = adjustReactions(reactions, reaction, +1);
      return { ...msg, reactions, myReaction: reaction };
    }),
  );
  return snapshot;
}

/** Restore a snapshot taken by optimisticMyReaction (mutation error rollback). */
export function restoreChatCache(
  qc: QueryClient,
  chatId: string,
  snapshot: ChatPages | undefined,
): void {
  if (snapshot) qc.setQueryData(chatMessagesKey(chatId), snapshot);
}

/** Merge a freshly-arrived (or just-sent) message into its chat's cache, deduped by id. */
export function mergeIncomingMessage(qc: QueryClient, message: ChatMessage): void {
  qc.setQueryData<ChatPages>(chatMessagesKey(message.chatId), (old) => {
    if (!old) return old; // chat not open / not loaded — it'll fetch fresh on open
    if (old.pages.some((page) => page.some((m) => m.id === message.id))) return old;
    const pages = old.pages.slice();
    pages[0] = [message, ...(pages[0] ?? [])];
    return { ...old, pages };
  });
}

/** Drop a deleted message from its chat's cache (moderator MESSAGE_DELETED). */
export function removeMessageFromCache(
  qc: QueryClient,
  ref: { id: number; chatId: string },
): void {
  qc.setQueryData<ChatPages>(chatMessagesKey(ref.chatId), (old) => {
    if (!old) return old;
    return { ...old, pages: old.pages.map((page) => page.filter((m) => m.id !== ref.id)) };
  });
}
