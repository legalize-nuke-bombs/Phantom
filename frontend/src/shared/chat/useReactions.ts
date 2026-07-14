// Reaction hooks. Mirrors the backend viewing feature:
//   POST   /api/chat/viewings/reactions           {messageId, reaction}  — upsert my reaction
//   DELETE /api/chat/viewings/reactions           {messageId}            — clear my reaction
//
// Marking messages read has no hook here any more: the backend records the view on the GET that
// fetches the messages, so loading a chat IS reading it. Live messages (arriving while the chat
// is open) are marked read by the consume-on-sight path in RealtimeProvider.
//
// No refetch-on-success (that blanket-invalidated the whole chat on every tap). The server
// announces every view/reaction change as a VIEWING frame, and RealtimeProvider patches the
// message's aggregates from it in place. For MY OWN reaction we patch optimistically here so the
// highlight + count move instantly; RealtimeProvider then SKIPS my reaction's echo (so it isn't
// double-counted) and rolls forward everyone else's.

import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, ApiError } from '@/shared/api/client';
import { optimisticMyReaction, restoreChatCache, type ChatPages } from './chatCache';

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
