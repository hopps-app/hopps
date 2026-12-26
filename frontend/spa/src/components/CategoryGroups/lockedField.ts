import type { MouseEvent } from 'react';

/**
 * Props that make a text field read-only and keep it from taking the focus at all (no tab stop, no click focus, so no caret
 * or focus ring). What locks it is explained by the notice on the page.
 */
export function lockedFieldProps(locked: boolean | undefined) {
    return locked
        ? {
              readOnly: true,
              tabIndex: -1,
              onMouseDown: (event: MouseEvent) => event.preventDefault(),
          }
        : {};
}
