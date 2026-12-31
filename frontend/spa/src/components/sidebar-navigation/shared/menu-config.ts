import { HandCoins } from 'lucide-react';

import type { MenuItem } from './types';

import { HouseIcon, LandmarkIcon, ListIcon, NetworkIcon, ReceiptIcon, SettingsIcon, SheetIcon, TagIcon } from '@/components/ui/icons/lineIcons';

export const menuConfig: MenuItem[] = [
    {
        id: 'dashboard',
        label: 'menu.dashboard',
        icon: HouseIcon,
        path: '/dashboard',
    },
    {
        id: 'receipts',
        label: 'menu.receipts',
        icon: ReceiptIcon,
        path: '/receipts',
        badgeLabel: 'menu.badge.receipts',
    },
    {
        id: 'reimbursements',
        label: 'menu.reimbursements',
        icon: HandCoins,
        path: '/reimbursements',
        badgeLabel: 'menu.badge.reimbursements',
    },
    {
        id: 'structure',
        label: 'menu.structure',
        icon: NetworkIcon,
        path: '/structure',
    },
    {
        id: 'transactions',
        label: 'menu.transactions',
        icon: ListIcon,
        path: '/transactions',
        badgeLabel: 'menu.badge.transactions',
    },
    {
        id: 'bank-accounts',
        label: 'menu.bankAccounts',
        icon: LandmarkIcon,
        path: '/bank-accounts',
        badgeLabel: 'menu.badge.bankAccounts',
    },
    {
        id: 'categories',
        label: 'menu.categories',
        icon: TagIcon,
        path: '/admin/categories',
    },
    {
        id: 'reports',
        label: 'menu.reports',
        icon: SheetIcon,
        path: '/reports',
    },
];

/** Entries of the current user's menu at the bottom of the sidebar, above signing out. */
export const userMenuConfig: MenuItem[] = [
    {
        id: 'profile',
        label: 'settings.menu.profile',
        icon: 'Avatar',
        path: '/profile',
    },
    {
        id: 'settings',
        label: 'settings.menu.settings',
        icon: SettingsIcon,
        path: '/settings',
    },
];
