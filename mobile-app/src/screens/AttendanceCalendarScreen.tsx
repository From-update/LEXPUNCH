import React, { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useAuth } from '../context/AuthContext';
import { mobileApi } from '../services/api';
import { BRAND } from '../theme';
import type { AttendanceRecord } from '../types';

export function AttendanceCalendarScreen() {
  const { theme } = useAuth();
  const [cursor, setCursor] = useState(() => new Date());
  const [byDay, setByDay] = useState<Record<number, string>>({});

  useEffect(() => {
    const y = cursor.getFullYear();
    const m = cursor.getMonth();
    const from = `${y}-${String(m + 1).padStart(2, '0')}-01`;
    const lastDay = new Date(y, m + 1, 0).getDate();
    const to = `${y}-${String(m + 1).padStart(2, '0')}-${String(lastDay).padStart(2, '0')}`;

    mobileApi
      .get(`/attendance/history?fromDate=${from}&toDate=${to}&page=0&size=40`)
      .then((res) => {
        const items: AttendanceRecord[] = res.data.data.items || [];
        const map: Record<number, string> = {};
        for (const r of items) {
          const dayNum = Number(r.attendanceDate.split('-')[2]);
          map[dayNum] = r.status;
        }
        setByDay(map);
      })
      .catch(() => {});
  }, [cursor]);

  const year = cursor.getFullYear();
  const month = cursor.getMonth();
  const firstDow = new Date(year, month, 1).getDay();
  const daysInMonth = new Date(year, month + 1, 0).getDate();

  const colorFor = (status?: string) => {
    if (!status) return 'transparent';
    if (status === 'PRESENT') return '#D1FAE5';
    if (status === 'LATE' || status === 'UNDER_REVIEW') return '#FEF3C7';
    if (status === 'ON_LEAVE') return '#E0F2FE';
    return '#FFE4E6';
  };

  return (
    <ScrollView style={[styles.container, { backgroundColor: theme.bg }]} contentContainerStyle={{ padding: 18 }}>
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <View style={styles.header}>
          <TouchableOpacity onPress={() => setCursor(new Date(year, month - 1, 1))}>
            <Text style={{ color: BRAND.primary, fontWeight: '700' }}>← Prev</Text>
          </TouchableOpacity>
          <Text style={{ color: theme.text, fontWeight: '700', fontSize: 16 }}>
            {cursor.toLocaleString('en', { month: 'long', year: 'numeric' })}
          </Text>
          <TouchableOpacity onPress={() => setCursor(new Date(year, month + 1, 1))}>
            <Text style={{ color: BRAND.primary, fontWeight: '700' }}>Next →</Text>
          </TouchableOpacity>
        </View>

        <View style={styles.grid}>
          {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((d) => (
            <Text key={d} style={[styles.dow, { color: theme.muted }]}>{d}</Text>
          ))}
          {Array.from({ length: firstDow }, (_, i) => (
            <View key={`empty-${i}`} style={styles.cell} />
          ))}
          {Array.from({ length: daysInMonth }, (_, i) => {
            const day = i + 1;
            const st = byDay[day];
            return (
              <View key={day} style={[styles.cell, { backgroundColor: colorFor(st), borderColor: theme.border }]}>
                <Text style={{ fontWeight: '700', color: st ? '#17151D' : theme.text, fontSize: 12 }}>{day}</Text>
                {st ? <Text style={{ fontSize: 8, color: '#475569' }}>{st.slice(0, 4)}</Text> : null}
              </View>
            );
          })}
        </View>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderRadius: 20, borderWidth: 1, padding: 16 },
  header: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 },
  grid: { flexDirection: 'row', flexWrap: 'wrap' },
  dow: { width: '14.28%', textAlign: 'center', fontSize: 11, fontWeight: '600', marginBottom: 8 },
  cell: { width: '14.28%', height: 46, alignItems: 'center', justifyContent: 'center', borderRadius: 10 },
});
