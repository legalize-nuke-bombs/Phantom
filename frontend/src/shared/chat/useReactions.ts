// Viewing + reactions hooks. Mirrors the backend viewing feature:
//   POST   /api/chat/viewings                     {chatId, messageIds}   — mark seen
//   POST   /api/chat/viewings/reactions           {messageId, reaction}  — upsert my reaction
//   DELETE /api/chat/viewings/reactions           {messageId}            — clear my reaction
//
// The message-list endpoint ships per-message aggregates (views + reactions grouped by
// emoji), and the server pushes a VIEWING notification when any of them changes. So —
// same rule as the rest of realtime — we don't hand-patch aggregates from a single row;
// on our own success we invalidate the chat's messages and let the server recompute the
// exact totals. The VIEWING frame does the same for other people's reactions.

import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, ApiError } from '@/shared/api/client';
import { chatMessagesKey } from './chatCache';

/**
 * Mark the WHOLE chat as read — one call, no id list. The backend bulk-inserts a view for
 * every message the user hasn't seen yet, and skips public / favorites chats. Invalidate on
 * success so the fresh view counts render. Call it on open + whenever a new message lands.
 */
export function useReadChat(chatId: string) {
  const qc = useQueryClient();
  return useMutation<void, ApiError, void>({
    mutationFn: () => api.post<void>('/chat/viewings/read', { chatId }),
    onSuccess: () => qc.invalidateQueries({ queryKey: chatMessagesKey(chatId) }),
  });
}

/** Upsert my reaction on a message (gated like sending a message: Echo + rate limit). */
export function usePostReaction(chatId: string) {
  const qc = useQueryClient();
  return useMutation<void, ApiError, { messageId: number; reaction: string }>({
    mutationFn: ({ messageId, reaction }) =>
      api.post<void>('/chat/viewings/reactions', { messageId, reaction }),
    onSuccess: () => qc.invalidateQueries({ queryKey: chatMessagesKey(chatId) }),
  });
}

/** Clear my reaction (the underlying view stays; reaction goes back to null). */
export function useDeleteReaction(chatId: string) {
  const qc = useQueryClient();
  return useMutation<void, ApiError, number>({
    mutationFn: (messageId) => api.del<void>('/chat/viewings/reactions', { messageId }),
    onSuccess: () => qc.invalidateQueries({ queryKey: chatMessagesKey(chatId) }),
  });
}
