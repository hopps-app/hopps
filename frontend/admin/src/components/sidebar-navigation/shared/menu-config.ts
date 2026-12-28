import { Building2, CircleHelp, LayoutDashboard, LayoutTemplate, MessageSquareText, Network } from 'lucide-react';

import type { MenuItem } from './types';

import { hopplerEnabled } from '@/services/apiClient';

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
    // Needs the Hoppler service; without VITE_HOPPLER_API_URL there is nothing to show.
    ...(hopplerEnabled
        ? [
              {
                  id: 'reports',
                  label: 'menu.reports',
                  icon: 'ChatBubble' as const,
                  lucideIcon: MessageSquareText,
                  path: '/reports',
              },
              {
                  id: 'faq',
                  label: 'menu.faq',
                  icon: 'QuestionMarkCircled' as const,
                  lucideIcon: CircleHelp,
                  path: '/faq',
              },
          ]
        : []),
    {
        id: 'templates',
        label: 'menu.templates',
        icon: 'Copy',
        lucideIcon: LayoutTemplate,
        path: '/templates',
    },
];
