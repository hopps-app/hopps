import { useQuery } from '@tanstack/react-query';

import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

export const bommelStatisticsKeys = {
    all: ['bommelStatistics'] as const,
    byOrg: (orgId: number, startDate: string | undefined, endDate: string | undefined, includeDrafts: boolean) =>
        [...bommelStatisticsKeys.all, orgId, startDate ?? '', endDate ?? '', includeDrafts] as const,
};

/**
 * Income and expenses booked directly on each bommel of the organization (not summed over sub-bommels), for an
 * inclusive `yyyy-MM-dd` range; a missing bound is open.
 */
export function useBommelStatistics(startDate: string | undefined, endDate: string | undefined, includeDrafts: boolean) {
    const organizationId = useStore((s) => s.organization?.id);
    return useQuery({
        queryKey: bommelStatisticsKeys.byOrg(organizationId ?? 0, startDate, endDate, includeDrafts),
        // api-client orders params alphabetically: bommels2(orgId, aggregate, endDate, includeDrafts, startDate)
        queryFn: () => apiService.orgService.bommels2(organizationId as number, false, endDate, includeDrafts, startDate),
        enabled: !!organizationId,
    });
}
