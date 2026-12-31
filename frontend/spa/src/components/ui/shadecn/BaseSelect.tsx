import { CheckIcon, ChevronDownIcon, ChevronUpIcon, LockClosedIcon } from '@radix-ui/react-icons';
import * as SelectPrimitive from '@radix-ui/react-select';
import * as React from 'react';

import { cn } from '@/lib/utils';

const BaseSelect = SelectPrimitive.Root;
BaseSelect.displayName = 'BaseSelect';

const SelectGroup = SelectPrimitive.Group;

const SelectValue = SelectPrimitive.Value;

const SelectTrigger = React.forwardRef<
    React.ElementRef<typeof SelectPrimitive.Trigger>,
    React.ComponentPropsWithoutRef<typeof SelectPrimitive.Trigger> & { error?: boolean; icon?: React.ReactNode }
>(({ className, children, error, icon, ...props }, ref) => (
    <SelectPrimitive.Trigger
        ref={ref}
        className={cn(
            'flex w-full gap-2 text-gray-800 dark:text-gray-100 text-sm items-center justify-between whitespace-nowrap',
            'border px-3 h-10 rounded-xl outline-none bg-white dark:bg-[var(--purple-50)] transition-colors',
            'placeholder:text-muted-foreground disabled:cursor-not-allowed disabled:opacity-50 [&>span]:line-clamp-1',
            'focus-visible:outline-none',
            error
                ? 'border-red-500 focus-visible:border-red-500 data-[state=open]:border-red-500'
                : // Resting hairline plus a soft purple tint when open/focused, instead of a full-strength purple outline.
                  'border-[#E0E0E6] dark:border-gray-700 focus-visible:border-[var(--purple-300)] data-[state=open]:border-[var(--purple-300)] data-[state=open]:ring-2 data-[state=open]:ring-[var(--purple-50)] focus-visible:ring-2 focus-visible:ring-[var(--purple-50)]',
            className
        )}
        {...props}
    >
        {children}
        <SelectPrimitive.Icon asChild>{icon ?? <ChevronDownIcon className="h-4 w-4 text-[#666] dark:text-gray-400" />}</SelectPrimitive.Icon>
    </SelectPrimitive.Trigger>
));
SelectTrigger.displayName = SelectPrimitive.Trigger.displayName;

const SelectScrollUpButton = React.forwardRef<
    React.ElementRef<typeof SelectPrimitive.ScrollUpButton>,
    React.ComponentPropsWithoutRef<typeof SelectPrimitive.ScrollUpButton>
>(({ className, ...props }, ref) => (
    <SelectPrimitive.ScrollUpButton ref={ref} className={cn('flex cursor-default items-center justify-center py-1', className)} {...props}>
        <ChevronUpIcon />
    </SelectPrimitive.ScrollUpButton>
));
SelectScrollUpButton.displayName = SelectPrimitive.ScrollUpButton.displayName;

const SelectScrollDownButton = React.forwardRef<
    React.ElementRef<typeof SelectPrimitive.ScrollDownButton>,
    React.ComponentPropsWithoutRef<typeof SelectPrimitive.ScrollDownButton>
>(({ className, ...props }, ref) => (
    <SelectPrimitive.ScrollDownButton ref={ref} className={cn('flex cursor-default items-center justify-center py-1', className)} {...props}>
        <ChevronDownIcon />
    </SelectPrimitive.ScrollDownButton>
));
SelectScrollDownButton.displayName = SelectPrimitive.ScrollDownButton.displayName;

const SelectContent = React.forwardRef<React.ElementRef<typeof SelectPrimitive.Content>, React.ComponentPropsWithoutRef<typeof SelectPrimitive.Content>>(
    ({ className, children, position = 'popper', ...props }, ref) => (
        <SelectPrimitive.Portal>
            <SelectPrimitive.Content
                ref={ref}
                className={cn(
                    // `border` alone resolves to currentColor because the `border` token is an invalid hsl(#hex),
                    // which painted the panel outline near-black — pin it to the hairline colour instead.
                    // z-[110]: the list is portaled to <body>, so it must sit above dialogs (overlay z-[100], content
                    // z-[101]); with z-50 a select inside a dialog opened invisibly behind it.
                    'relative z-[110] max-h-96 min-w-[8rem] overflow-hidden rounded-xl border border-[#E9E9EE] dark:border-gray-700 bg-popover text-popover-foreground shadow-lg data-[state=open]:animate-in data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=open]:fade-in-0 data-[state=closed]:zoom-out-95 data-[state=open]:zoom-in-95 data-[side=bottom]:slide-in-from-top-2 data-[side=left]:slide-in-from-right-2 data-[side=right]:slide-in-from-left-2 data-[side=top]:slide-in-from-bottom-2',
                    position === 'popper' && 'data-[side=left]:-translate-x-1 data-[side=right]:translate-x-1 data-[side=top]:-translate-y-1',
                    className
                )}
                position={position}
                {...props}
            >
                <SelectScrollUpButton />
                <SelectPrimitive.Viewport
                    className={cn('p-1', position === 'popper' && 'h-[var(--radix-select-trigger-height)] w-full min-w-[var(--radix-select-trigger-width)]')}
                >
                    {children}
                </SelectPrimitive.Viewport>
                <SelectScrollDownButton />
            </SelectPrimitive.Content>
        </SelectPrimitive.Portal>
    )
);
SelectContent.displayName = SelectPrimitive.Content.displayName;

const SelectLabel = React.forwardRef<React.ElementRef<typeof SelectPrimitive.Label>, React.ComponentPropsWithoutRef<typeof SelectPrimitive.Label>>(
    ({ className, ...props }, ref) => <SelectPrimitive.Label ref={ref} className={cn('px-2 py-1.5 text-sm font-semibold', className)} {...props} />
);
SelectLabel.displayName = SelectPrimitive.Label.displayName;

type SelectItemProps = React.ComponentPropsWithoutRef<typeof SelectPrimitive.Item> & {
    /** A line of explanation under the label, in the list only: the field shows just the label once chosen. */
    description?: React.ReactNode;
    /** Marks an entry that exists but cannot be chosen by this user, with a lock; combine with `disabled`. */
    locked?: boolean;
};

const SelectItem = React.forwardRef<React.ElementRef<typeof SelectPrimitive.Item>, SelectItemProps>(
    ({ className, children, description, locked, ...props }, ref) => (
        <SelectPrimitive.Item
            ref={ref}
            className={cn(
                'relative flex w-full cursor-default select-none items-center rounded-sm py-1.5 pl-2 pr-8 text-sm outline-none focus:bg-accent focus:text-accent-foreground data-[disabled]:pointer-events-none data-[disabled]:opacity-50',
                className
            )}
            {...props}
        >
            <span className="absolute right-2 flex h-3.5 w-3.5 items-center justify-center">
                <SelectPrimitive.ItemIndicator>
                    <CheckIcon className="h-4 w-4" />
                </SelectPrimitive.ItemIndicator>
            </span>
            {description || locked ? (
                <span className="flex min-w-0 flex-col gap-0.5">
                    <span className="flex items-center gap-1.5">
                        <SelectPrimitive.ItemText>{children}</SelectPrimitive.ItemText>
                        {locked && <LockClosedIcon aria-hidden="true" className="h-3.5 w-3.5 flex-shrink-0 text-[var(--purple-300)]" />}
                    </span>
                    {description && <span className="whitespace-normal text-xs leading-snug text-muted-foreground">{description}</span>}
                </span>
            ) : (
                <SelectPrimitive.ItemText>{children}</SelectPrimitive.ItemText>
            )}
        </SelectPrimitive.Item>
    )
);
SelectItem.displayName = SelectPrimitive.Item.displayName;

const SelectSeparator = React.forwardRef<React.ElementRef<typeof SelectPrimitive.Separator>, React.ComponentPropsWithoutRef<typeof SelectPrimitive.Separator>>(
    ({ className, ...props }, ref) => <SelectPrimitive.Separator ref={ref} className={cn('-mx-1 my-1 h-px bg-muted', className)} {...props} />
);
SelectSeparator.displayName = SelectPrimitive.Separator.displayName;

export {
    BaseSelect,
    SelectGroup,
    SelectValue,
    SelectTrigger,
    SelectContent,
    SelectLabel,
    SelectItem,
    SelectSeparator,
    SelectScrollUpButton,
    SelectScrollDownButton,
};
