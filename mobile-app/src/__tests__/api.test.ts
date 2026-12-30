import Constants from 'expo-constants';
import {
  getApiBaseUrl,
  mapPunchErrorMessage,
  normalizeApiBaseUrl,
  resolveApiBaseUrl,
  setRuntimeApiBaseUrl,
} from '../services/api';

describe('Mobile error mapping & API URL resolution', () => {
  it('maps generic errors safely', () => {
    const mapped = mapPunchErrorMessage(new Error('GPS timeout'));
    expect(mapped.code).toBe('UNKNOWN');
    expect(mapped.message).toBe('GPS timeout');
  });

  it('uses LAN hostUri when extra.apiBaseUrl and env are not set', () => {
    const origExtra = Constants.expoConfig?.extra;
    const origHost = Constants.expoConfig?.hostUri;
    if (Constants.expoConfig) {
      Constants.expoConfig.extra = {};
      Constants.expoConfig.hostUri = '192.168.0.106:8082';
    }
    expect(resolveApiBaseUrl()).toBe('http://192.168.0.106:8081/api/v1');
    if (Constants.expoConfig) {
      Constants.expoConfig.extra = origExtra;
      Constants.expoConfig.hostUri = origHost;
    }
  });

  it('normalizes and overrides runtime API URL cleanly', () => {
    expect(normalizeApiBaseUrl('http://192.168.0.106:8081/')).toBe('http://192.168.0.106:8081/api/v1');
    setRuntimeApiBaseUrl('https://api.lexpunch.example.com');
    expect(getApiBaseUrl()).toBe('https://api.lexpunch.example.com/api/v1');
    setRuntimeApiBaseUrl(null);
  });
});
