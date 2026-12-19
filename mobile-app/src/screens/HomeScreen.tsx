import React, { useCallback, useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import { Ionicons } from '@expo/vector-icons';
import * as Crypto from 'expo-crypto';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import { getOfflineQueue, syncPendingOfflinePunches } from '../services/offlineQueue';
import { BRAND } from '../theme';
import type { EmployeeDashboard } from '../types';

export function HomeScreen() {
  const { user, theme, deviceId } = useAuth();
  const navigation = useNavigation<any>();

  const [dash, setDash] = useState<EmployeeDashboard | null>(null);
  const [pendingQueueCount, setPendingQueueCount] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  const [feedback, setFeedback] = useState('');

  const load = useCallback(async () => {
    setRefreshing(true);
    try {
      const [res, queue] = await Promise.all([
        mobileApi.get('/attendance/me'),
        getOfflineQueue(),
      ]);
      setDash(res.data.data);
      setPendingQueueCount(queue.filter((q) => q.localStatus === 'PENDING').length);
    } catch (err) {
      setFeedback(mapPunchErrorMessage(err).message);
    } finally {
      setRefreshing(false);
    }
  }, []);

  useFocusEffect(
    useCallback(() => {
      void load();
    }, [load])
  );

  const handleBreak = async (action: 'BREAK_START' | 'BREAK_END') => {
    setFeedback('');
    try {
      const res = await mobileApi.post('/attendance/break', {
        idempotencyKey: Crypto.randomUUID(),
        action,
        deviceIdentifier: deviceId,
      });
      setFeedback(res.data.data.message);
      await load();
    } catch (err) {
      setFeedback(mapPunchErrorMessage(err).message);
    }
  };

  const handleSyncOffline = async () => {
    try {
      const r = await syncPendingOfflinePunches();
      setFeedback(`Synchronized ${r.synced} offline punch(es). Remaining pending: ${r.remaining}.`);
      await load();
    } catch (err) {
      setFeedback(mapPunchErrorMessage(err).message);
    }
  };

  const needsEnrollment = user?.faceEnrollmentStatus !== 'ENROLLED';
  const punchAction = dash?.nextRecommendedAction || 'CHECK_IN';

  const formatTime = (iso: string | null) =>
    iso ? new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '--:--';

  const formatHours = (mins: number) => `${Math.floor(mins / 60)}h ${mins % 60}m`;

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: theme.bg }]}
      contentContainerStyle={{ padding: 18, paddingBottom: 32 }}
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void load()} />}
    >
      {/* Header Hero Card */}
      <View style={styles.heroCard}>
        <View style={styles.heroTop}>
          <View>
            <Text style={styles.heroCompany}>{dash?.companyName || user?.companyName || 'LexPunch'}</Text>
            <Text style={styles.heroName}>{dash?.employeeName || user?.fullName}</Text>
            <Text style={styles.heroMeta}>
              ID: {dash?.employeeCode || user?.employeeCode || '-'} · {dash?.branchName || user?.branchName || 'HQ'}
            </Text>
          </View>
          <View style={styles.statusPill}>
            <Text style={styles.statusPillText}>{(dash?.currentStatus || 'READY').replaceAll('_', ' ')}</Text>
          </View>
        </View>

        <View style={styles.shiftBar}>
          <Ionicons name="time-outline" size={16} color="#F5D0FE" />
          <Text style={styles.shiftText}>
            {dash?.todayDate || new Date().toISOString().slice(0, 10)} ·{' '}
            {dash?.assignedShift
              ? `${dash.assignedShift.name} (${dash.assignedShift.startTime.slice(0, 5)}–${dash.assignedShift.endTime.slice(0, 5)})`
              : 'General Shift'}
          </Text>
        </View>
      </View>

      {needsEnrollment && (
        <TouchableOpacity style={styles.enrollAlert} onPress={() => navigation.navigate('FaceEnrollment')}>
          <Ionicons name="person-circle-outline" size={24} color="#7E22CE" />
          <View style={{ flex: 1 }}>
            <Text style={{ fontWeight: '700', color: '#581C87', fontSize: 14 }}>Face Enrollment Required</Text>
            <Text style={{ color: '#6B21A8', fontSize: 12 }}>Tap to review consent & register your face before checking in.</Text>
          </View>
          <Ionicons name="chevron-forward" size={20} color="#7E22CE" />
        </TouchableOpacity>
      )}

      {pendingQueueCount > 0 && (
        <TouchableOpacity style={styles.offlineBanner} onPress={() => void handleSyncOffline()}>
          <Ionicons name="cloud-upload-outline" size={20} color="#B45309" />
          <Text style={{ flex: 1, color: '#92400E', fontSize: 12, fontWeight: '600' }}>
            {pendingQueueCount} offline punch(es) waiting to sync. Tap to sync now.
          </Text>
        </TouchableOpacity>
      )}

      {feedback ? (
        <View style={[styles.feedbackBox, { backgroundColor: theme.card, borderColor: theme.border }]}>
          <Text style={{ color: theme.text, fontSize: 13 }}>{feedback}</Text>
        </View>
      ) : null}

      {/* Prominent Dynamic Check-In / Check-Out CTA */}
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        {punchAction === 'CHECK_IN' && (
          <TouchableOpacity
            style={styles.punchBtn}
            onPress={() => navigation.navigate(needsEnrollment ? 'FaceEnrollment' : 'CheckIn')}
          >
            <Ionicons name="finger-print-outline" size={26} color="#FFFFFF" />
            <Text style={styles.punchBtnText}>Check In with Face & GPS</Text>
          </TouchableOpacity>
        )}

        {punchAction === 'CHECK_OUT' && (
          <View style={{ gap: 10 }}>
            <TouchableOpacity
              style={[styles.punchBtn, { backgroundColor: '#17151D' }]}
              onPress={() => navigation.navigate('CheckOut')}
            >
              <Ionicons name="log-out-outline" size={24} color="#FFFFFF" />
              <Text style={styles.punchBtnText}>Check Out Now</Text>
            </TouchableOpacity>
            <TouchableOpacity style={styles.breakBtn} onPress={() => void handleBreak('BREAK_START')}>
              <Ionicons name="cafe-outline" size={18} color={BRAND.primary} />
              <Text style={{ color: BRAND.primary, fontWeight: '700' }}>Start Break</Text>
            </TouchableOpacity>
          </View>
        )}

        {punchAction === 'BREAK_END' && (
          <TouchableOpacity style={[styles.punchBtn, { backgroundColor: '#D97706' }]} onPress={() => void handleBreak('BREAK_END')}>
            <Ionicons name="play-circle-outline" size={24} color="#FFFFFF" />
            <Text style={styles.punchBtnText}>End Break & Resume Shift</Text>
          </TouchableOpacity>
        )}

        {punchAction === 'COMPLETED' && (
          <View style={{ alignItems: 'center', paddingVertical: 10 }}>
            <Ionicons name="checkmark-circle" size={38} color={BRAND.emerald} />
            <Text style={{ color: theme.text, fontWeight: '700', marginTop: 6 }}>Shift Attendance Completed</Text>
          </View>
        )}

        {/* Today's Time Stats */}
        <View style={styles.grid4}>
          <View style={styles.metricCell}>
            <Text style={[styles.metricLabel, { color: theme.muted }]}>Check In</Text>
            <Text style={[styles.metricVal, { color: theme.text }]}>{formatTime(dash?.checkInTime || null)}</Text>
          </View>
          <View style={styles.metricCell}>
            <Text style={[styles.metricLabel, { color: theme.muted }]}>Check Out</Text>
            <Text style={[styles.metricVal, { color: theme.text }]}>{formatTime(dash?.checkOutTime || null)}</Text>
          </View>
          <View style={styles.metricCell}>
            <Text style={[styles.metricLabel, { color: theme.muted }]}>Work Hrs</Text>
            <Text style={[styles.metricVal, { color: theme.text }]}>{formatHours(dash?.totalWorkMinutes || 0)}</Text>
          </View>
          <View style={styles.metricCell}>
            <Text style={[styles.metricLabel, { color: theme.muted }]}>Break</Text>
            <Text style={[styles.metricVal, { color: theme.text }]}>{dash?.totalBreakMinutes || 0}m</Text>
          </View>
        </View>
      </View>

      {/* Monthly Overview */}
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.sectionTitle, { color: theme.text }]}>This Month Summary</Text>
        <View style={styles.monthRow}>
          <View style={styles.monthBox}>
            <Text style={[styles.monthNum, { color: BRAND.emerald }]}>{dash?.monthlyPresentDays ?? 0}</Text>
            <Text style={[styles.monthLabel, { color: theme.muted }]}>Present</Text>
          </View>
          <View style={styles.monthBox}>
            <Text style={[styles.monthNum, { color: BRAND.rose }]}>{dash?.monthlyAbsentDays ?? 0}</Text>
            <Text style={[styles.monthLabel, { color: theme.muted }]}>Absent</Text>
          </View>
          <View style={styles.monthBox}>
            <Text style={[styles.monthNum, { color: BRAND.amber }]}>{dash?.monthlyLateCount ?? 0}</Text>
            <Text style={[styles.monthLabel, { color: theme.muted }]}>Late</Text>
          </View>
        </View>
      </View>

      {/* Quick Actions */}
      <View style={styles.quickGrid}>
        <TouchableOpacity style={[styles.quickCard, { backgroundColor: theme.card, borderColor: theme.border }]} onPress={() => navigation.navigate('FaceVerification')}>
          <Ionicons name="shield-checkmark-outline" size={22} color={BRAND.primary} />
          <Text style={[styles.quickText, { color: theme.text }]}>Verify Face</Text>
        </TouchableOpacity>
        <TouchableOpacity style={[styles.quickCard, { backgroundColor: theme.card, borderColor: theme.border }]} onPress={() => navigation.navigate('AttendanceCalendar')}>
          <Ionicons name="calendar-outline" size={22} color={BRAND.primary} />
          <Text style={[styles.quickText, { color: theme.text }]}>Calendar</Text>
        </TouchableOpacity>
        <TouchableOpacity style={[styles.quickCard, { backgroundColor: theme.card, borderColor: theme.border }]} onPress={() => navigation.navigate('LeaveApplication')}>
          <Ionicons name="document-text-outline" size={22} color={BRAND.primary} />
          <Text style={[styles.quickText, { color: theme.text }]}>Apply Leave</Text>
        </TouchableOpacity>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  heroCard: { backgroundColor: BRAND.secondary, borderRadius: 22, padding: 20, marginBottom: 16 },
  heroTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start' },
  heroCompany: { color: '#F5D0FE', fontSize: 12, fontWeight: '600', textTransform: 'uppercase' },
  heroName: { color: '#FFFFFF', fontSize: 22, fontWeight: '700', marginTop: 4 },
  heroMeta: { color: '#E9D5FF', fontSize: 12, marginTop: 4 },
  statusPill: { backgroundColor: 'rgba(255,255,255,0.18)', borderRadius: 20, paddingHorizontal: 10, paddingVertical: 4 },
  statusPillText: { color: '#FFFFFF', fontSize: 11, fontWeight: '700' },
  shiftBar: { flexDirection: 'row', alignItems: 'center', gap: 6, marginTop: 16, paddingTop: 12, borderTopWidth: 1, borderTopColor: 'rgba(255,255,255,0.15)' },
  shiftText: { color: '#FAF5FF', fontSize: 12, fontWeight: '500' },
  enrollAlert: { flexDirection: 'row', alignItems: 'center', gap: 10, backgroundColor: '#F3E8FF', borderRadius: 16, padding: 14, marginBottom: 14 },
  offlineBanner: { flexDirection: 'row', alignItems: 'center', gap: 10, backgroundColor: '#FEF3C7', borderRadius: 14, padding: 12, marginBottom: 14 },
  feedbackBox: { borderWidth: 1, borderRadius: 12, padding: 12, marginBottom: 14 },
  card: { borderRadius: 20, borderWidth: 1, padding: 18, marginBottom: 16 },
  punchBtn: { backgroundColor: BRAND.primary, borderRadius: 16, paddingVertical: 16, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 10 },
  punchBtnText: { color: '#FFFFFF', fontSize: 16, fontWeight: '700' },
  breakBtn: { borderWidth: 1.5, borderColor: BRAND.primary, borderRadius: 14, paddingVertical: 12, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8 },
  grid4: { flexDirection: 'row', justifyContent: 'space-between', marginTop: 18, paddingTop: 14, borderTopWidth: 1, borderTopColor: 'rgba(148,163,184,0.2)' },
  metricCell: { alignItems: 'center', flex: 1 },
  metricLabel: { fontSize: 11 },
  metricVal: { fontSize: 14, fontWeight: '700', marginTop: 4 },
  sectionTitle: { fontSize: 15, fontWeight: '700', marginBottom: 12 },
  monthRow: { flexDirection: 'row', gap: 10 },
  monthBox: { flex: 1, alignItems: 'center', paddingVertical: 12, borderRadius: 14, backgroundColor: 'rgba(171,44,179,0.06)' },
  monthNum: { fontSize: 22, fontWeight: '700' },
  monthLabel: { fontSize: 11, marginTop: 2 },
  quickGrid: { flexDirection: 'row', gap: 10 },
  quickCard: { flex: 1, borderWidth: 1, borderRadius: 16, padding: 14, alignItems: 'center', gap: 6 },
  quickText: { fontSize: 12, fontWeight: '600' },
});
