// Realtime contract — mirrors the backend notification/chat *Representation classes
// (com.example.phantom.notification.*, com.example.phantom.chat.message.*). Verified
// from source, not ENDPOINTS.md. Everything the server pushes over STOMP AND every
// item the REST notification feed returns is a NotificationEnvelope: a typed wrapper
// whose `payload` shape depends on `type`.

import type { Role, ShortUser } from '@/shared/types';

/** NotificationType enum (com.example.phantom.notification.NotificationType). */
export type NotificationType =
  | 'PRESENT_RECEIVED'
  | 'BANNED'
  | 'UNBANNED'
  | 'YOUR_MESSAGE_DELETED'
  | 'MESSAGE_RECEIVED'
  | 'MESSAGE_DELETED'
  // A view/reaction landed on a message in a chat I'm in — payload is a ViewingPayload
  // (which message, by whom, reaction or null). Live signal to patch that message's
  // aggregates in the chat cache; never bucketed.
  | 'VIEWING'
  | 'NEW_CHAT'
  // The chat I'm in was deleted, or I was kicked out of it — payload is the gone Chat.
  // A pure cache-eviction signal (like MESSAGE_DELETED): drop the chat's cache, refresh
  // the list, never bucket it.
  | 'CHAT_DELETED'
  | 'ROLE_CLAIMED'
  | 'WELCOME'
  | 'LEVEL_UP'
  // Another USER blocked / unblocked ME (NOT a chat ban — that's BANNED/UNBANNED). Payload
  // is the BlackRepresentation of the relationship (author = them, target = me). Informational
  // (→ misc inbox) but also flips my write-rights, so the handler reinvalidates blacklist+chats.
  | 'YOU_HAVE_BEEN_BLOCKED'
  | 'YOU_HAVE_BEEN_UNBLOCKED'
  | 'BROADCAST'
  | 'LOTTERY_IS_ENDING'
  | 'LOTTERY_ENDED'
  | 'YOU_WON_LOTTERY'
  | 'MASTER_WALLET_SET'
  | 'SWEEP_SCHEDULE_SET'
  | 'NEW_SWEEP'
  | 'NEW_WITHDRAWAL'
  | 'WITHDRAWAL_FAILED';

/**
 * NotificationRepresentation — the envelope for every pushed/persisted notification.
 * Same shape over WS and over GET /api/notifications. `payload` is type-dependent
 * (e.g. a ChatMessage for MESSAGE_RECEIVED, a PresentPayload for PRESENT_RECEIVED).
 */
export interface NotificationEnvelope<P = unknown> {
  id: number;
  timestamp: number; // epoch seconds
  type: NotificationType;
  payload: P;
}

/** FileRepresentation — a message attachment (no attachment support in v1). */
export interface FileRef {
  id: string; // UUID
  timestamp: number;
  user: ShortUser;
  name: string;
  size: number;
}

/**
 * MessageRepresentation — payload of MESSAGE_RECEIVED / MESSAGE_DELETED, and the item
 * shape of GET /api/chat/messages. NOTE: chatId is a STRING server-side (the global
 * chat's numeric id 1 arrives as "1").
 */
export interface ChatMessage {
  id: number;
  chatId: string;
  user: ShortUser;
  timestamp: number; // epoch seconds
  content: string;
  attachment: FileRef | null;
  // Aggregates the message-list endpoint now ships: total views + reaction counts grouped
  // by emoji. In a public (allowAuthorized) chat plain views aren't stored, so `views` there
  // reflects only rows created as a side-effect of reactions — the frontend renders whatever
  // the server sends.
  views: number;
  reactions: ReactionCount[];
  // The signed-in user's own reaction on this message (emoji), or null. Survives reload —
  // the reaction highlight/toggle reads this instead of session-local state.
  myReaction: string | null;
}

/** ReactionCount — one emoji and how many people reacted with it (embedded in ChatMessage). */
export interface ReactionCount {
  reaction: string;
  count: number;
}

/**
 * ViewingRepresentation — payload of VIEWING. One view/reaction row: `messageId` is what got
 * seen/reacted, `user` is who, `reaction` is the emoji or null (a plain view, or a reaction
 * that was just removed). Idempotent per (messageId, user).
 *
 * `previousReaction` + `created` describe the CHANGE this frame represents, so the client can
 * apply an exact delta to the message's aggregates without refetching: `created` — the viewing
 * row was newly inserted (a fresh view → views + 1); `previousReaction` — the emoji the row held
 * before (move one count from the old bucket to `reaction`'s). For a pure new view both are
 * "empty": created = true, previousReaction = reaction = null.
 */
export interface ViewingPayload {
  id: number;
  messageId: number;
  chatId: string;
  user: ShortUser;
  timestamp: number; // epoch seconds
  reaction: string | null;
  previousReaction: string | null;
  created: boolean;
}

/** PresentRepresentation — payload of PRESENT_RECEIVED. */
export interface PresentPayload {
  id: number;
  claimed: boolean;
  timestamp: number;
  amount: string; // decimal
  description: string | null;
  sender: ShortUser | null;
}

/** RoleClaimedPayload — payload of ROLE_CLAIMED. `user` = who changed it; `role` = the new role. */
export interface RoleClaimedPayload {
  user: ShortUser;
  role: Role;
}

/** BroadcastPayload — payload of BROADCAST. `user` = the moderator/owner who sent it. */
export interface BroadcastPayload {
  user: ShortUser;
  content: string;
}

/**
 * BlackRepresentation — payload of YOU_HAVE_BEEN_BLOCKED / YOU_HAVE_BEEN_UNBLOCKED: one
 * block relationship. `author` is who (un)blocked me, `target` is me. Declared INDEPENDENTLY
 * here (not imported from shared/chat/blacklist.ts) so the realtime layer owns its own wire
 * contract and doesn't take a dependency on the blacklist feature — minimal by design.
 */
export interface BlackRepresentation {
  id: number;
  author: ShortUser;
  target: ShortUser;
  timestamp: number; // epoch seconds
}
