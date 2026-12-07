// The last way the user interacted with the page: a pointer (mouse, touch, pen) or the keyboard.
let lastInput: 'pointer' | 'keyboard' = 'keyboard';

if (typeof document !== 'undefined') {
    document.addEventListener('pointerdown', () => (lastInput = 'pointer'), true);
    document.addEventListener('keydown', () => (lastInput = 'keyboard'), true);
}

/** Whether the last interaction was with a pointer rather than the keyboard. */
export function lastInputWasPointer(): boolean {
    return lastInput === 'pointer';
}
