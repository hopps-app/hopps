import hopplerImage from '../assets/hoppler-launcher.png';

/** Hoppler's upper body in a tinted tile: the face of Hoppler in the header and next to its messages. */
export function Avatar({ size }: { size: 'small' | 'large' }) {
    const large = size === 'large';
    return (
        <span className={`flex-none overflow-hidden bg-(--hpl-face) ${large ? 'size-[38px] rounded-xl' : 'size-[26px] rounded-lg'}`} aria-hidden="true">
            <img src={hopplerImage} alt="" draggable={false} data-hoppler-avatar="" className="size-full object-cover" />
        </span>
    );
}
