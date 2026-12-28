import { useQuery } from '@tanstack/react-query';

import { createHopplerClient } from '@/lib/hopplerClient';

export const myReportKeys = {
    all: ['hoppler', 'my-reports'] as const,
    detail: (id: string, lang: string) => ['hoppler', 'my-reports', id, lang] as const,
};

/** The reports the logged-in person sent to the hopps team, newest first. */
export function useMyReports() {
    return useQuery({
        queryKey: myReportKeys.all,
        queryFn: () => createHopplerClient()!.listMyReports(),
        enabled: createHopplerClient() !== undefined,
    });
}

/** One report with the answer of the team, in the language of the app. */
export function useMyReport(id: string | undefined, lang: string) {
    return useQuery({
        queryKey: myReportKeys.detail(id ?? '', lang),
        queryFn: () => createHopplerClient()!.getMyReport(id!, lang.startsWith('en') ? 'en' : 'de'),
        enabled: !!id && createHopplerClient() !== undefined,
        retry: false,
    });
}
