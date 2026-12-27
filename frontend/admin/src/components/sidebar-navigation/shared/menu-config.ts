import { Building2, LayoutDashboard, LayoutTemplate, Network } from 'lucide-react';

import type { MenuItem } from './types';

export const menuConfig: MenuItem[] = [
    {
        id: 'overview',
        label: 'menu.overview',
        icon: 'Dashboard',
        lucideIcon: LayoutDashboard,
        path: '/overview',
    },
    {
        id: 'organizations',
        label: 'menu.organizations',
        // Radix has no building glyph; `icon` is an unused fallback here.
        icon: 'IdCard',
        lucideIcon: Building2,
        path: '/organizations',
    },
    {
        id: 'verbaende',
        label: 'menu.verbaende',
        icon: 'Share1',
        lucideIcon: Network,
        path: '/verbaende',
    },
    {
        id: 'templates',
        label: 'menu.templates',
        icon: 'Copy',
        lucideIcon: LayoutTemplate,
        path: '/templates',
    },
];
