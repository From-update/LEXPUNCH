import axios from 'axios';
import Constants from 'expo-constants';
import * as SecureStore from 'expo-secure-store';

const ACCESS_KEY = 'lexpunch_access_token';
const REFRESH_KEY = 'lexpunch_refresh_token';

export function resolveApiBaseUrl(): string {
  const envUrl = process.env.EXPO_PUBLIC_API_BASE_URL?.trim();
  if (envUrl) return envUrl;

  const extraUrl = (Constants.expoConfig?.extra?.apiBaseUrl as string | undefined)?.trim();
  if (extraUrl) return extraUrl;

  // In Expo Go on a physical phone, derive the host machine LAN IP from Metro's hostUri
  const rawHostUri =
    Constants.expoConfig?.hostUri ||
    (Constants as unknown as { expoGoConfig?: { debuggerHost?: string } }).expoGoConfig?.debuggerHost;
  if (rawHostUri) {
    const host = rawHostUri.split(':')[0]?.trim();
    if (
      host &&
      host !== 'localhost' &&
      host !== '127.0.0.1' &&
      !host.endsWith('.exp.direct') &&
      !host.includes('ngrok')
    ) {
      return `http://${host}:8081/api/v1`;
    }
  }

  return 'http://10.0.2.2:8081/api/v1';
}

export const API_BASE_URL: string = resolveApiBaseUrl();

let runtimeApiBaseUrl: string | null = null;

/** Normalizes a user-provided server origin or /api/v1 URL. */
export function normalizeApiBaseUrl(raw: string): string {
  const cleaned = raw.trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/\s]+/i.test(cleaned)) {
    throw new Error('Server URL must start with http:// or https://');
  }
  return cleaned.endsWith('/api/v1') ? cleaned : `${cleaned}/api/v1`;
}

/** Sets or clears a runtime server override loaded from local storage. */
export function setRuntimeApiBaseUrl(url: string | null): void {
  if (!url || !url.trim()) {
    runtimeApiBaseUrl = null;
    return;
  }
  runtimeApiBaseUrl = normalizeApiBaseUrl(url);
}

/** Returns the active backend API URL (runtime override or resolved default). */
export function getApiBaseUrl(): string {
  return runtimeApiBaseUrl || API_BASE_URL;
}

export const secureTokens = {
  async getAccess() {
    return SecureStore.getItemAsync(ACCESS_KEY);
  },
  async getRefresh() {
    return SecureStore.getItemAsync(REFRESH_KEY);
  },
  async setTokens(access: string, refresh: string) {
    await SecureStore.setItemAsync(ACCESS_KEY, access);
    await SecureStore.setItemAsync(REFRESH_KEY, refresh);
  },
  async clear() {
    await SecureStore.deleteItemAsync(ACCESS_KEY);
    await SecureStore.deleteItemAsync(REFRESH_KEY);
  },
};

export const mobileApi = axios.create({
  baseURL: API_BASE_URL,
  timeout: 20000,
});

mobileApi.interceptors.request.use(async (config) => {
  config.baseURL = getApiBaseUrl();
  const token = await secureTokens.getAccess();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshing: Promise<string | null> | null = null;

mobileApi.interceptors.response.use(
  (res) => res,
  async (err) => {
    const original = err.config;
    if (err.response?.status === 401 && !original?._retry && !original?.url?.includes('/auth/login')) {
      original._retry = true;
      const rt = await secureTokens.getRefresh();
      if (!rt) {
        await secureTokens.clear();
        return Promise.reject(err);
      }
      if (!refreshing) {
        refreshing = axios
          .post(`${getApiBaseUrl()}/auth/refresh`, { refreshToken: rt })
          .then(async (res) => {
            const { accessToken, refreshToken } = res.data.data;
            await secureTokens.setTokens(accessToken, refreshToken);
            return accessToken as string;
          })
          .catch(async () => {
            await secureTokens.clear();
            return null;
          })
          .finally(() => {
            refreshing = null;
          });
      }
      const next = await refreshing;
      if (next) {
        original.headers.Authorization = `Bearer ${next}`;
        return mobileApi(original);
      }
    }
    return Promise.reject(err);
  }
);

export function mapPunchErrorMessage(err: unknown): { code: string; message: string } {
  if (axios.isAxiosError(err)) {
    if (!err.response) {
      return { code: 'NETWORK_FAILURE', message: 'Unable to reach LexPunch servers. Your punch can be queued offline securely.' };
    }
    const code = String(err.response.data?.code || 'ERROR');
    const serverMsg = String(err.response.data?.message || err.message);
    const friendly: Record<string, string> = {
      FACE_MISMATCH: 'Face mismatch: Your face did not match your enrolled profile. Try good lighting or submit a manual attendance request.',
      NO_FACE_DETECTED: 'No face detected in front camera frame. Center your face inside the oval.',
      MULTIPLE_FACES_DETECTED: 'Multiple faces detected. Ensure only you are in the camera frame.',
      LOW_DETECTION_CONFIDENCE: 'Face detection confidence below threshold. Face the camera directly in good light.',
      FACE_TOO_SMALL: 'Face is too far away. Move closer to the front camera.',
      IMAGE_TOO_BLURRY: 'Image is too blurry. Hold your phone steady and retry.',
      IMAGE_TOO_DARK: 'Lighting is too dark. Move to a brighter area and retry.',
      IMAGE_OVEREXPOSED: 'Too bright or backlit. Reduce glare and retry.',
      LOW_CONTRAST: 'Low contrast image. Ensure even lighting on your face.',
      EXTREME_HEAD_POSE: 'Look straight into the front camera without tilting your head.',
      BORDERLINE_CONFIDENCE: 'Face match confidence was borderline. Please retry in clearer lighting.',
      LIVENESS_FAILED: 'Liveness check failed. Blink naturally or move slightly during capture.',
      MULTI_FRAME_LIVENESS_REQUIRED: 'Liveness verification requires live multi-frame capture.',
      STATIC_FRAME_REPLAY_DETECTED: 'Static image or spoof detected. Please capture live with natural movement.',
      OUTSIDE_GEOFENCE: 'Outside office radius. Move within your workplace geofence or submit an exception.',
      OUTSIDE_GEOFENCE_REASON_REQUIRED: serverMsg,
      DUPLICATE_PUNCH: 'Duplicate punch blocked: You already recorded this attendance action.',
      INVALID_PUNCH_SEQUENCE: serverMsg,
      ACCOUNT_INACTIVE: 'Your employee account or company subscription is inactive. Contact HR.',
      FACE_NOT_ENROLLED: 'Please complete face enrollment before punching attendance.',
    };
    return { code, message: friendly[code] || serverMsg };
  }
  return { code: 'UNKNOWN', message: err instanceof Error ? err.message : 'Unexpected error occurred.' };
}
