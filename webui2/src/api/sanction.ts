import Request from './Request';

export interface PunishTypeOption {
  punishType: number;
  name: string;
  description: string;
  tradeMask: number;
  defaultHours: number;
}

export interface SanctionItem {
  id: string;
  category: string;
  sourceTable: string;
  mId: number | null;
  accountname: string;
  characNo: number | null;
  characName: string | null;
  ip: string | null;
  punishType: number | null;
  typeName: string;
  detail: string;
  startTime: string;
  endTime: string;
  reason: string;
  adminId: string;
  online: boolean;
  keys: Record<string, any>;
}

export interface SanctionListResponse {
  summary: {
    totalActive: number;
    memberPunishCount: number;
    tradeLimitCount: number;
    banCount: number;
    hackLogCount: number;
    ipPunishCount: number;
    otherCount: number;
  };
  punishTypes: PunishTypeOption[];
  items: SanctionItem[];
  superAdmin: boolean;
}

export interface AccountSanctionSummary {
  count: number;
  labels: string[];
}

export const SanctionApi = {
  list(params?: { keyword?: string; mId?: number; category?: string; includeHackLogs?: boolean }) {
    const query = new URLSearchParams();
    if (params?.keyword) query.set('keyword', params.keyword);
    if (params?.mId) query.set('mId', String(params.mId));
    if (params?.category) query.set('category', params.category);
    if (params?.includeHackLogs !== undefined) query.set('includeHackLogs', String(params.includeHackLogs));
    const qs = query.toString();
    return Request.get<SanctionListResponse>(`api/v1/sanctions${qs ? `?${qs}` : ''}`);
  },
  presets() {
    return Request.get<PunishTypeOption[]>('api/v1/sanctions/presets');
  },
  accountSummary(mIds: number[]) {
    if (!mIds.length) return Promise.resolve({ data: {} as Record<number, AccountSanctionSummary> });
    const qs = mIds.map((id) => `mIds=${encodeURIComponent(String(id))}`).join('&');
    return Request.get<Record<number, AccountSanctionSummary>>(`api/v1/sanctions/account-summary?${qs}`);
  },
  apply(payload: {
    mId?: number;
    characNo?: number;
    punishType: number;
    durationHours?: number;
    permanent?: boolean;
    reason?: string;
    kickIfOnline?: boolean;
  }) {
    return Request.post<any>('api/v1/sanctions/apply', payload);
  },
  release(category: string, keys: Record<string, any>) {
    return Request.post<any>('api/v1/sanctions/release', { category, keys });
  },
  releaseAccount(mId: number, includeHackLogs = true) {
    return Request.post<any>('api/v1/sanctions/release-account', { mId, includeHackLogs });
  },
  releaseAll(includeHackLogs = true) {
    return Request.post<any>('api/v1/sanctions/release-all', { includeHackLogs });
  },
};
