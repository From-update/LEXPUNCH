import React, { useCallback, useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import { useAuth } from '../context/AuthContext';
import { mobileApi } from '../services/api';
import { getOfflineQueue, syncPendingOfflinePunches } from '../services/offlineQueue';
import { BRAND } from '../theme';
import type { AttendanceRecord, QueuedOfflinePunch } from '../types';

export function AttendanceHistoryScreen() {
  const { theme } = useAuth();
  const [records, setRecords] = useState<AttendanceRecord[]>([]);
  const [offlineItems, setOfflineItems] = useState<QueuedOfflinePunch[]>([]);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [res, q] = await Promise.all([
        mobileApi.get('/attendance/history?page=0&size=30'),
        getOfflineQueue(),
      ]);
      setRecords(res.data.data.items || []);
      setOfflineItems(q);
    } catch {
      const q = await getOfflineQueue();
      setOfflineItems(q);
    } finally {
      setLoading(false);
    }
  }, []);

  useFocusEffect(
    useCallback(() => {
      void load();
    }, [load])
  );

  const badgeColor = (status: string) => {
    const s = status.toUpperCase();
    if (s === 'PRESENT' || s === 'APPROVED' || s === 'SYNCED') return BRAND.emerald;
    if (s === 'LATE' || s === 'PENDING' || s === 'UNDER_REVIEW') return BRAND.amber;
    if (s === 'ABSENT' || s === 'REJECTED') return BRAND.rose;
    return BRAND.primary;
  };

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: theme.bg }]}
      contentContainerStyle={{ padding: 16 }}
      refreshControl={<RefreshControl refreshing={loading} onRefresh={() => void load()} />}
    >
      {offlineItems.length > 0 && (
        <View style={{ marginBottom: 16 }}>
          <View style={styles.rowBetween}>
            <Text style={[styles.section, { color: theme.text }]}>Offline Sync Queue</Text>
            <TouchableOpacity onPress={() => void syncPendingOfflinePunches().then(load)}>
              <Text style={{ color: BRAND.primary, fontWeight: '700', fontSize: 12 }}>Sync Now</Text>
            </TouchableOpacity>
          </View>
          {offlineItems.map((item) => (
            <View key={item.idempotencyKey} style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
              <View style={styles.rowBetween}>
                <Text style={{ color: theme.text, fontWeight: '700' }}>{item.punchType}</Text>
                <Text style={[styles.badge, { backgroundColor: badgeColor(item.localStatus) }]}>
                  {item.localStatus.replaceAll('_', ' ')}
                </Text>
              </View>
              <Text style={{ color: theme.muted, fontSize: 12, marginTop: 4 }}>
                Captured: {new Date(item.clientCapturedAt).toLocaleString()}
              </Text>
              {item.serverMessage ? <Text style={{ color: theme.muted, fontSize: 12, marginTop: 2 }}>{item.serverMessage}</Text> : null}
            </View>
          ))}
        </View>
      )}

      <Text style={[styles.section, { color: theme.text }]}>Verified Attendance History</Text>
      {records.length === 0 ? (
        <Text style={{ color: theme.muted, marginTop: 12 }}>No attendance records yet.</Text>
      ) : (
        records.map((r) => (
          <View key={r.id} style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
            <View style={styles.rowBetween}>
              <Text style={{ color: theme.text, fontWeight: '700', fontSize: 15 }}>{r.attendanceDate}</Text>
              <Text style={[styles.badge, { backgroundColor: badgeColor(r.status) }]}>
                {r.status.replaceAll('_', ' ')}
              </Text>
            </View>
            <View style={[styles.rowBetween, { marginTop: 8 }]}>
              <Text style={{ color: theme.muted, fontSize: 12 }}>
                In: {r.firstCheckInAt ? new Date(r.firstCheckInAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '--'}
              </Text>
              <Text style={{ color: theme.muted, fontSize: 12 }}>
                Out: {r.lastCheckOutAt ? new Date(r.lastCheckOutAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '--'}
              </Text>
              <Text style={{ color: theme.text, fontWeight: '600', fontSize: 12 }}>
                {Math.floor(r.totalWorkMinutes / 60)}h {r.totalWorkMinutes % 60}m
              </Text>
            </View>
          </View>
        ))
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  section: { fontSize: 16, fontWeight: '700', marginBottom: 10 },
  card: { borderWidth: 1, borderRadius: 16, padding: 14, marginBottom: 10 },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  badge: { color: '#FFFFFF', fontSize: 10, fontWeight: '700', paddingHorizontal: 8, paddingVertical: 3, borderRadius: 10, overflow: 'hidden' },
});
