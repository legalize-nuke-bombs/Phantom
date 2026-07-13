// The per-message actions popover (Telegram-style). Lives next to MessageBubble; the bubble
// owns *when* it opens (right-click, long-press) and *what* the actions do (the reaction +
// delete mutations) — this file owns the chrome: a horizontal bar of big ANIMATED reaction
// emoji on top (when the user may react) and a small "Удалить → Точно удалить?" menu below
// (when the user may delete).
//
// Positioning, two axes:
//  - vertical: opens above the bubble by default, but flips below when there isn't room above
//    (measured against the viewport after mount) — so a message near the top edge isn't clipped.
//  - horizontal: always grows to the RIGHT (`left-0`) into the chat column, never leftward under
//    the sidebar. The bar scrolls horizontally if it ever overflows a narrow viewport.

import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Trash2 } from 'lucide-react';
import clsx from 'clsx';

import { AnimatedEmoji } from './AnimatedEmoji';

/** Which side of the bubble the popover opens toward (a hint; it flips if there's no room). */
export type MenuAnchor = { side: 'top' | 'bottom' };

/** The reaction palette — popular / expressive picks, each exactly 2 UTF-16 units (backend caps
 *  reaction at @Size(min=2,max=2)). Rendered as animated Noto emoji. */
export const REACTION_EMOJIS = ['❤️', '🔥', '😂', '🥰', '👍', '😮', '🎉', '😭'] as const;

// Gap from the viewport edge kept when deciding whether the popover fits on a side.
const EDGE_GAP = 12;

export default function MessageActionsMenu({
  anchor,
  onClose,
  canReact,
  myReaction,
  onReact,
  canDelete,
  onDelete,
  deleting,
}: {
  anchor: MenuAnchor;
  onClose: () => void;
  canReact: boolean;
  myReaction: string | null;
  onReact: (emoji: string) => void;
  canDelete: boolean;
  onDelete: () => void;
  deleting: boolean;
}) {
  const [confirming, setConfirming] = useState(false);
  const [side, setSide] = useState<'top' | 'bottom'>(anchor.side);
  const panelRef = useRef<HTMLDivElement>(null);

  // Measure ONCE on mount: if the default side clips against the viewport edge, flip to the
  // other. Deps [] (not [side]) on purpose — keying on side ping-pongs forever when neither
  // side has full room (that was the "Maximum update depth" crash).
  useLayoutEffect(() => {
    const el = panelRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    if (anchor.side === 'top' && rect.top < EDGE_GAP) setSide('bottom');
    else if (anchor.side === 'bottom' && rect.bottom > window.innerHeight - EDGE_GAP) setSide('top');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    panelRef.current?.focus();
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') {
        e.stopPropagation();
        onClose();
      }
    }
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onClose]);

  return (
    <>
      <div
        className="fixed inset-0 z-10"
        aria-hidden
        onClick={onClose}
        onContextMenu={(e) => {
          e.preventDefault();
          onClose();
        }}
        onTouchMove={onClose}
        onWheel={onClose}
      />

      <div
        ref={panelRef}
        role="menu"
        aria-label="Действия с сообщением"
        tabIndex={-1}
        className={clsx(
          'absolute left-0 z-20 flex flex-col gap-1.5 outline-none',
          side === 'top' ? 'bottom-full mb-1.5' : 'top-full mt-1.5',
        )}
      >
        {canReact ? (
          <div className="flex max-w-[calc(100vw-5rem)] items-center gap-0.5 overflow-x-auto rounded-full border border-edge bg-panel px-1.5 py-1 shadow-xl">
            {REACTION_EMOJIS.map((emoji) => (
              <button
                key={emoji}
                type="button"
                role="menuitem"
                aria-label={`Реакция ${emoji}`}
                onClick={() => onReact(emoji)}
                className={clsx(
                  'grid size-10 shrink-0 place-items-center rounded-full transition-transform duration-150 hover:scale-125 focus:outline-none focus-visible:scale-125',
                  myReaction === emoji && 'bg-ton/20',
                )}
              >
                <AnimatedEmoji emoji={emoji} size={30} />
              </button>
            ))}
          </div>
        ) : null}

        {canDelete ? (
          <div className="min-w-[10rem] overflow-hidden rounded-xl border border-edge bg-panel shadow-xl">
            {confirming ? (
              <>
                <p className="px-3 pb-1 pt-2.5 text-xs text-muted">Точно удалить?</p>
                <button
                  type="button"
                  role="menuitem"
                  onClick={onDelete}
                  disabled={deleting}
                  className="flex w-full items-center gap-2.5 px-3 py-2.5 text-left text-sm font-medium text-lose transition-colors hover:bg-lose/10 focus:outline-none focus-visible:bg-lose/10 disabled:opacity-50"
                >
                  <Trash2 size={16} strokeWidth={2} />
                  {deleting ? 'Удаление…' : 'Точно удалить'}
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => setConfirming(false)}
                  disabled={deleting}
                  className="flex w-full items-center gap-2.5 border-t border-edge px-3 py-2.5 text-left text-sm text-muted transition-colors hover:bg-panel-2 hover:text-fg focus:outline-none focus-visible:bg-panel-2 disabled:opacity-50"
                >
                  Отмена
                </button>
              </>
            ) : (
              <button
                type="button"
                role="menuitem"
                onClick={() => setConfirming(true)}
                className="flex w-full items-center gap-2.5 px-3 py-2.5 text-left text-sm text-lose transition-colors hover:bg-lose/10 focus:outline-none focus-visible:bg-lose/10"
              >
                <Trash2 size={16} strokeWidth={2} />
                Удалить
              </button>
            )}
          </div>
        ) : null}
      </div>
    </>
  );
}
