// Viewing + reactions hooks. Mirrors the backend viewing feature:
//   POST   /api/chat/viewings/read                {chatId}               — mark the chat read
//   POST   /api/chat/viewings/reactions           {messageId, reaction}  — upsert my reaction
//   DELETE /api/chat/viewings/reactions           {messageId}            — clear my reaction
//
// No refetch-on-success any more (that blanket-invalidated the whole chat on every tap). The
// server announces every view/reaction change as a VIEWING frame, and RealtimeProvider patches
// the message's aggregates from it in place. For MY OWN reaction we patch optimistically here so
// the highlight + count move instantly; RealtimeProvider then SKIPS my reaction's echo (so it
// isn't double-counted) and rolls forward everyone else's.

import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, ApiError } from '@/shared/api/client';
import { optimisticMyReaction, restoreChatCache, type ChatPages } from './chatCache';

/**
 * Mark the WHOLE chat as read — one call, no id list. The backend inserts a view for every
 * message the user hasn't seen yet (skipping public / favorites chats) and announces each as a
 * VIEWING frame, so read receipts / view counters reach the other side live. Nothing to do on
 * success locally: my read only bumps OTHER people's messages' counters, which arrive the same
 * way. Call it on open + whenever a new message lands.
 */
export function useReadChat(chatId: string) {
  return useMutation<void, ApiError, void>({
    mutationFn: () => api.post<void>('/chat/viewings/read', { chatId }),
  });
}

/** Rollback context: the chat cache exactly as it was before the optimistic patch. */
interface ReactionContext {
  snapshot: ChatPages | undefined;
}

/** Upsert my reaction on a message (gated like sending a message: Echo + rate limit). Optimistic:
 *  my highlight + the count move at once; rolled back if the server rejects it. */
export function usePostReaction(chatId: string) {
  const qc = useQueryClient();
  return useMutation<void, ApiError, { messageId: number; reaction: string }, ReactionContext>({
    mutationFn: ({ messageId, reaction }) =>
      api.post<void>('/chat/viewings/reactions', { messageId, reaction }),
    onMutate: ({ messageId, reaction }) => ({
      snapshot: optimisticMyReaction(qc, chatId, messageId, reaction),
    }),
    onError: (_err, _vars, ctx) => restoreChatCache(qc, chatId, ctx?.snapshot),
  });
}

/** Clear my reaction (the underlying view stays; reaction goes back to null). Optimistic + rollback. */
export function useDeleteReaction(chatId: string) {
  const qc = useQueryClient();
  return useMutation<void, ApiError, number, ReactionContext>({
    mutationFn: (messageId) => api.del<void>('/chat/viewings/reactions', { messageId }),
    onMutate: (messageId) => ({ snapshot: optimisticMyReaction(qc, chatId, messageId, null) }),
    onError: (_err, _vars, ctx) => restoreChatCache(qc, chatId, ctx?.snapshot),
  });
}
