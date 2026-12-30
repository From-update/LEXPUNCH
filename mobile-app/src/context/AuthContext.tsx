import AsyncStorage from '@react-native-async-storage/async-storage';
import NetInfo from '@react-native-community/netinfo';
import * as Crypto from 'expo-crypto';
import React, { createContext, useContext, useEffect, useState } from 'react';
import { getApiBaseUrl, mobileApi, normalizeApiBaseUrl, secureTokens, setRuntimeApiBaseUrl } from '../services/api';
import { registerDeviceForPushAsync } from '../services/notifications';
import { syncPendingOfflinePunches } from '../services/offlineQueue';
import { AppTheme, darkTheme, lightTheme } from '../theme';
import type { UserProfile } from '../types';

interface AuthContextValue {
  user: UserProfile | null;
  loading: boolean;
  onboarded: boolean;
  completeOnboarding: () => Promise<void>;
  deviceId: string;
  apiBaseUrl: string;
  updateApiBaseUrl: (url: string | null) => Promise<string>;
  theme: AppTheme;
  toggleTheme: () => Promise<void>;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  refreshProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [onboarded, setOnboarded] = useState(false);
  const [deviceId, setDeviceId] = useState('lexpunch-device');
  const [apiBaseUrl, setApiBaseUrl] = useState(getApiBaseUrl());
  const [isDark, setIsDark] = useState(false);

  const refreshProfile = async () => {
    const token = await secureTokens.getAccess();
    if (!token) {
      setUser(null);
      return;
    }
    try {
      const res = await mobileApi.get('/auth/me');
      setUser(res.data.data);
    } catch {
      await secureTokens.clear();
      setUser(null);
    }
  };

  useEffect(() => {
    const boot = async () => {
      try {
        const [ob, themePref, storedDevId, storedApiUrl] = await Promise.all([
          AsyncStorage.getItem('lexpunch_onboarded'),
          AsyncStorage.getItem('lexpunch_theme'),
          AsyncStorage.getItem('lexpunch_device_id'),
          AsyncStorage.getItem('lexpunch_api_base_url'),
        ]);
        if (storedApiUrl) {
          try {
            setRuntimeApiBaseUrl(storedApiUrl);
            setApiBaseUrl(getApiBaseUrl());
          } catch {
            await AsyncStorage.removeItem('lexpunch_api_base_url');
          }
        }
        setOnboarded(ob === '1');
        setIsDark(themePref === 'dark');
        let devId = storedDevId;
        if (!devId) {
          devId = Crypto.randomUUID();
          await AsyncStorage.setItem('lexpunch_device_id', devId);
        }
        setDeviceId(devId);
        await refreshProfile();
      } finally {
        setLoading(false);
      }
    };
    void boot();
  }, []);

  // Auto-sync offline queue whenever connectivity returns while signed in
  useEffect(() => {
    if (!user) return;
    const unsub = NetInfo.addEventListener((state) => {
      if (state.isConnected && state.isInternetReachable !== false) {
        void syncPendingOfflinePunches().catch(() => {});
      }
    });
    return () => unsub();
  }, [user]);

  const login = async (email: string, password: string) => {
    const res = await mobileApi.post('/auth/login', {
      email,
      password,
      deviceIdentifier: deviceId,
      platform: 'MOBILE',
    });
    const { accessToken, refreshToken, user: profile } = res.data.data;
    await secureTokens.setTokens(accessToken, refreshToken);
    setUser(profile);
    void registerDeviceForPushAsync(deviceId);
  };

  const logout = async () => {
    try {
      const rt = await secureTokens.getRefresh();
      await mobileApi.post('/auth/logout', { refreshToken: rt });
    } catch {
      // Ignore logout network error
    } finally {
      await secureTokens.clear();
      setUser(null);
    }
  };

  const completeOnboarding = async () => {
    await AsyncStorage.setItem('lexpunch_onboarded', '1');
    setOnboarded(true);
  };

  const toggleTheme = async () => {
    const next = !isDark;
    setIsDark(next);
    await AsyncStorage.setItem('lexpunch_theme', next ? 'dark' : 'light');
  };

  const updateApiBaseUrl = async (url: string | null): Promise<string> => {
    if (!url || !url.trim()) {
      await AsyncStorage.removeItem('lexpunch_api_base_url');
      setRuntimeApiBaseUrl(null);
    } else {
      const normalized = normalizeApiBaseUrl(url);
      await AsyncStorage.setItem('lexpunch_api_base_url', normalized);
      setRuntimeApiBaseUrl(normalized);
    }
    const resolved = getApiBaseUrl();
    setApiBaseUrl(resolved);
    return resolved;
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        onboarded,
        completeOnboarding,
        deviceId,
        apiBaseUrl,
        updateApiBaseUrl,
        theme: isDark ? darkTheme : lightTheme,
        toggleTheme,
        login,
        logout,
        refreshProfile,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
