import AsyncStorage from '@react-native-async-storage/async-storage';
import * as Crypto from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';
import { mobileApi } from './api';
import type { QueuedOfflinePunch } from '../types';

const STORAGE_KEY = 'lexpunch_offline_queue_v1';
const CRYPTO_KEY_ALIAS = 'lexpunch_offline_cipher_key';

async function getOrCreateSecretKey(): Promise<string> {
  let existing = await SecureStore.getItemAsync(CRYPTO_KEY_ALIAS);
  if (!existing) {
    const bytes = await Crypto.getRandomBytesAsync(32);
    existing = Array.from(bytes)
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
    await SecureStore.setItemAsync(CRYPTO_KEY_ALIAS, existing);
  }
  return existing;
}

async function deriveKeystream(secretHex: string, nonceHex: string, byteLength: number): Promise<Uint8Array> {
  const out = new Uint8Array(byteLength);
  let offset = 0;
  let counter = 0;
  while (offset < byteLength) {
    const blockHex = await Crypto.digestStringAsync(
      Crypto.CryptoDigestAlgorithm.SHA256,
      `${secretHex}:${nonceHex}:${counter++}`
    );
    for (let i = 0; i < 32 && offset < byteLength; i++) {
      out[offset++] = parseInt(blockHex.slice(i * 2, i * 2 + 2), 16);
    }
  }
  return out;
}

function utf8ToBytes(str: string): Uint8Array {
  const encoded = unescape(encodeURIComponent(str));
  const out = new Uint8Array(encoded.length);
  for (let i = 0; i < encoded.length; i++) out[i] = encoded.charCodeAt(i);
  return out;
}

function bytesToUtf8(bytes: Uint8Array): string {
  let s = '';
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return decodeURIComponent(escape(s));
}

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function hexToBytes(hex: string): Uint8Array {
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

export async function encryptQueueJson(plainJson: string): Promise<string> {
  const secret = await getOrCreateSecretKey();
  const nonceBytes = await Crypto.getRandomBytesAsync(16);
  const nonceHex = bytesToHex(nonceBytes);
  const plainBytes = utf8ToBytes(plainJson);
  const stream = await deriveKeystream(secret, nonceHex, plainBytes.length);
  const cipher = new Uint8Array(plainBytes.length);
  for (let i = 0; i < plainBytes.length; i++) {
    cipher[i] = plainBytes[i] ^ stream[i];
  }
  const cipherHex = bytesToHex(cipher);
  const mac = await Crypto.digestStringAsync(
    Crypto.CryptoDigestAlgorithm.SHA256,
    `${secret}:${nonceHex}:${cipherHex}`
  );
  return JSON.stringify({ v: 1, n: nonceHex, c: cipherHex, m: mac });
}

export async function decryptQueueJson(envelopeStr: string): Promise<string> {
  const env = JSON.parse(envelopeStr) as { v: number; n: string; c: string; m: string };
  const secret = await getOrCreateSecretKey();
  const expectedMac = await Crypto.digestStringAsync(
    Crypto.CryptoDigestAlgorithm.SHA256,
    `${secret}:${env.n}:${env.c}`
  );
  if (expectedMac !== env.m) {
    throw new Error('Offline queue integrity check failed.');
  }
  const cipher = hexToBytes(env.c);
  const stream = await deriveKeystream(secret, env.n, cipher.length);
  const plain = new Uint8Array(cipher.length);
  for (let i = 0; i < cipher.length; i++) {
    plain[i] = cipher[i] ^ stream[i];
  }
  return bytesToUtf8(plain);
}

export async function getOfflineQueue(): Promise<QueuedOfflinePunch[]> {
  const raw = await AsyncStorage.getItem(STORAGE_KEY);
  if (!raw) return [];
  try {
    const json = await decryptQueueJson(raw);
    return JSON.parse(json) as QueuedOfflinePunch[];
  } catch {
    return [];
  }
}

async function saveOfflineQueue(items: QueuedOfflinePunch[]): Promise<void> {
  const encrypted = await encryptQueueJson(JSON.stringify(items));
  await AsyncStorage.setItem(STORAGE_KEY, encrypted);
}

export async function enqueueOfflinePunch(item: Omit<QueuedOfflinePunch, 'localStatus'>): Promise<QueuedOfflinePunch[]> {
  const queue = await getOfflineQueue();
  if (queue.some((q) => q.idempotencyKey === item.idempotencyKey)) {
    return queue;
  }
  const next: QueuedOfflinePunch[] = [{ ...item, localStatus: 'PENDING' }, ...queue];
  await saveOfflineQueue(next);
  return next;
}

export async function syncPendingOfflinePunches(): Promise<{ synced: number; remaining: number }> {
  const queue = await getOfflineQueue();
  const pending = queue.filter((q) => q.localStatus === 'PENDING');
  if (pending.length === 0) {
    return { synced: 0, remaining: 0 };
  }

  const res = await mobileApi.post('/attendance/offline-sync', {
    items: pending.map((p) => ({
      idempotencyKey: p.idempotencyKey,
      punchType: p.punchType,
      clientCapturedAt: p.clientCapturedAt,
      latitude: p.latitude,
      longitude: p.longitude,
      gpsAccuracyMeters: p.gpsAccuracyMeters,
      mockLocationDetected: p.mockLocationDetected,
      deviceIdentifier: p.deviceIdentifier,
      framesB64: p.framesB64,
      notes: p.notes || 'Queued during offline connectivity',
    })),
  });

  const results: Array<{ idempotencyKey: string; syncStatus: string; message: string }> = res.data.data || [];
  const byKey = new Map(results.map((r) => [r.idempotencyKey, r]));

  const updated = queue.map((q) => {
    const r = byKey.get(q.idempotencyKey);
    if (!r) return q;
    const statusMap: Record<string, QueuedOfflinePunch['localStatus']> = {
      SYNCED: 'SYNCED',
      DUPLICATE: 'SYNCED',
      UNDER_REVIEW: 'UNDER_REVIEW',
      REJECTED: 'REJECTED',
    };
    return {
      ...q,
      localStatus: statusMap[r.syncStatus] || 'UNDER_REVIEW',
      serverMessage: r.message,
    };
  });

  await saveOfflineQueue(updated);
  const remaining = updated.filter((q) => q.localStatus === 'PENDING').length;
  return { synced: results.length, remaining };
}
