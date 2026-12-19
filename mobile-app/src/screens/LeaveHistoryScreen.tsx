import React, { useCallback, useState } from 'react';
import { Alert, RefreshControl, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import { BRAND } from '../theme';
import type { LeaveRequestItem } from '../types';

export function LeaveHistoryScreen() {
  const { theme } = useAuth();
  const navigation = useNavigation<any>();
  const [items, setItems] = useState<LeaveRequestItem[]>([]);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await mobileApi.get('/leaves?page=0&size=30');
      setItems(res.data.data.items || []);
    } finally {
      setLoading(false);
    }
  }, []);

  useFocusEffect(
    useCallback(() => {
      void load();
    }, [load])
  );

  const cancel = async (id: string) => {
    try {
      await mobileApi.patch(`/leaves/${id}/cancel`);
      await load();
    } catch (err) {
      Alert.alert('Cannot Cancel', mapPunchErrorMessage(err).message);
    }
  };

  const badgeColor = (s: string) =>
    s === 'APPROVED' ? BRAND.emerald : s === 'REJECTED' ? BRAND.rose : s === 'PENDING' ? BRAND.amber : '#64748B';

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: theme.bg }]}
      contentContainerStyle={{ padding: 16 }}
      refreshControl={<RefreshControl refreshing={loading} onRefresh={() => void load()} />}
    >
      <TouchableOpacity style={styles.applyBtn} onPress={() => navigation.navigate('LeaveApplication')}>
        <Text style={styles.applyBtnText}>+ Apply for Leave</Text>
      </TouchableOpacity>

      {items.length === 0 ? (
        <Text style={{ color: theme.muted, textAlign: 'center', marginTop: 24 }}>No leave requests yet.</Text>
      ) : (
        items.map((lr) => (
          <View key={lr.id} style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
            <View style={styles.rowBetween}>
              <Text style={{ color: theme.text, fontWeight: '700', fontSize: 15 }}>
                {lr.leaveTypeName} ({lr.totalDays}d)
              </Text>
              <Text style={[styles.badge, { backgroundColor: badgeColor(lr.status) }]}>{lr.status}</Text>
            </View>
            <Text style={{ color: theme.muted, fontSize: 12, marginTop: 4 }}>
              {lr.startDate} to {lr.endDate}
            </Text>
            <Text style={{ color: theme.text, fontSize: 13, marginTop: 6 }}>{lr.reason}</Text>
            {lr.reviewerRemarks ? (
              <Text style={{ color: theme.muted, fontSize: 12, marginTop: 4 }}>Remarks: {lr.reviewerRemarks}</Text>
            ) : null}
            {lr.status === 'PENDING' && (
              <TouchableOpacity style={styles.cancelBtn} onPress={() => void cancel(lr.id)}>
                <Text style={{ color: BRAND.rose, fontWeight: '600', fontSize: 12 }}>Cancel Request</Text>
              </TouchableOpacity>
            )}
          </View>
        ))
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  applyBtn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 14, alignItems: 'center', marginBottom: 16 },
  applyBtnText: { color: '#FFFFFF', fontWeight: '700', fontSize: 14 },
  card: { borderWidth: 1, borderRadius: 16, padding: 14, marginBottom: 10 },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  badge: { color: '#FFF', fontSize: 10, fontWeight: '700', paddingHorizontal: 8, paddingVertical: 3, borderRadius: 10, overflow: 'hidden' },
  cancelBtn: { marginTop: 10, alignSelf: 'flex-start' },
});
