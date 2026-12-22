import { HopplerLogo } from './HopplerLogo';

/** The hopps mark in a tinted tile: the face of Hoppler in the header and next to its messages. */
export function Avatar({ size }: { size: 'small' | 'large' }) {
    const large = size === 'large';
    return (
        <span className={`grid flex-none place-items-center bg-pp-tint text-pp-ink ${large ? 'size-[38px] rounded-xl' : 'size-[26px] rounded-lg'}`} aria-hidden="true">
            <HopplerLogo size={large ? 24 : 16} />
        </span>
    );
}
