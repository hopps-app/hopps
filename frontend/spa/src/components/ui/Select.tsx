import * as _ from 'lodash';
import { useRef, useState } from 'react';

import { Label } from './Label.tsx';

import { BaseSelect, SelectItem, SelectContent, SelectTrigger, SelectValue, SelectGroup } from '@/components/ui/shadecn/BaseSelect.tsx';
import { cn } from '@/lib/utils';

export interface SelectItem {
    label: string;
    value: string | number;
    /** A line of explanation under the label in the open list; the field itself shows only the label. */
    description?: string;
    /** The entry is shown but cannot be chosen. */
    disabled?: boolean;
    /** Shows a lock, for an entry that is disabled because the user may not choose it. */
    locked?: boolean;
}

interface SelectProps {
    value?: string;
    items: SelectItem[];
    onValueChanged?: (value: string) => void;
    label?: string;
    placeholder?: string;
    className?: string;
    error?: string;
    required?: boolean;
    disabled?: boolean;
    /** Accessible name of the field when it has no visible {@link label}, e.g. inside a table row. */
    ariaLabel?: string;
    /** `sm`: a lower, narrower field for selects inside table rows. */
    size?: 'default' | 'sm';
    /**
     * Always open the list below the field, shortened to the space there (scrollable), instead of letting it flip
     * upwards when there is more room above. For long lists in forms, where an upward list hides the fields above.
     */
    openDownwards?: boolean;
}

function Select(props: SelectProps) {
    const {
        value,
        items,
        onValueChanged,
        label,
        placeholder,
        className,
        error,
        required,
        disabled,
        openDownwards,
        ariaLabel,
        size = 'default',
        ...otherProps
    } = props;
    const [id] = useState(_.uniqueId('select-'));
    const hasDescriptions = items.some((item) => item.description);
    const errorId = `${id}-error`;
    // Radix mirrors a programmatic `value` change into a hidden native <select> and reports the outcome through
    // onValueChange. When the matching <option> is not registered yet (e.g. right after react-hook-form's reset()),
    // the native select falls back to "" and Radix would clear the field. Items never carry an empty value, so an
    // empty string can only be that artefact and is ignored.
    const pickedWithPointer = useRef(false);
    const handleValueChange = (next: string) => {
        if (next === '') return;
        onValueChanged?.(next);
    };
    return (
        <div className={`grid w-full items-center gap-1.5 ${className}`}>
            {label && (
                <Label htmlFor={id} className={error ? 'text-red-500' : ''} required={required}>
                    {label}
                </Label>
            )}
            <BaseSelect name={id} value={value} onValueChange={handleValueChange} disabled={disabled} {...otherProps}>
                <SelectTrigger
                    id={id}
                    error={!!error}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={error ? errorId : undefined}
                    aria-required={required || undefined}
                    aria-label={label ? undefined : ariaLabel}
                    className={size === 'sm' ? 'h-8 w-[150px] max-w-full rounded-[10px] px-2.5' : undefined}
                >
                    <SelectValue placeholder={placeholder || 'Select'} className="placeholder:text-muted" />
                </SelectTrigger>
                <SelectContent
                    // After a pick with the mouse the focus must not jump back to the field, or its focus ring stays on
                    // like a hover; with the keyboard it returns as usual.
                    onPointerUpCapture={() => {
                        pickedWithPointer.current = true;
                    }}
                    onCloseAutoFocus={(event) => {
                        if (pickedWithPointer.current) {
                            event.preventDefault();
                        }
                        pickedWithPointer.current = false;
                    }}
                    {...(openDownwards && {
                        side: 'bottom' as const,
                        avoidCollisions: false,
                    })}
                    className={cn(
                        openDownwards && 'max-h-[min(24rem,var(--radix-select-content-available-height))]',
                        // Entries with a description need room for it, also in a narrow field.
                        hasDescriptions && 'min-w-[min(20rem,var(--radix-select-content-available-width))]'
                    )}
                >
                    <SelectGroup>
                        {items.map((item) => (
                            <SelectItem
                                key={item.value}
                                value={String(item.value)}
                                description={item.description}
                                disabled={item.disabled}
                                locked={item.locked}
                            >
                                {item.label}
                            </SelectItem>
                        ))}
                    </SelectGroup>
                </SelectContent>
            </BaseSelect>
            {error && (
                <p id={errorId} role="alert" className="text-xs text-red-500 mt-0.5 animate-in fade-in slide-in-from-top-1 duration-200">
                    {error}
                </p>
            )}
        </div>
    );
}

export default Select;
