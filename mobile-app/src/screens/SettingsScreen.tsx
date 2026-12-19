import React from 'react';
import { Alert, ScrollView, StyleSheet, Switch, Text, TouchableOpacity, View } from 'react-native';
import { useAuth } from '../context/AuthContext';
import { API_BASE_URL } from '../services/api';
import { syncPendingOfflinePunches } from '../services/offlineQueue';
import { BRAND } from '../theme';

export function SettingsScreen() {
  const { theme, toggleTheme, deviceId, logout } = useAuth();

  const handleSync = async () => {
    try {
      const r = await syncPendingOfflinePunches();
      Alert.alert('Offline Sync', `Synced ${r.synced} punch(es). Remaining pending: ${r.remaining}.`);
    } catch {
      Alert.alert('Sync Failed', 'Check your internet connection and retry.');
    }
  };

  return (
    <ScrollView style={[styles.container, { backgroundColor: theme.bg }]} contentContainerStyle={{ padding: 18 }}>
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <View style={styles.rowBetween}>
          <View>
            <Text style={{ color: theme.text, fontWeight: '700', fontSize: 15 }}>Dark Appearance</Text>
            <Text style={{ color: theme.muted, fontSize: 12 }}>Switch between LexPunch Light and Dark mode</Text>
          </View>
          <Switch value={theme.isDark} onValueChange={() => void toggleTheme()} trackColor={{ true: BRAND.primary }} />
        </View>
      </View>

      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={{ color: theme.text, fontWeight: '700', fontSize: 15 }}>Device & Offline Queue</Text>
        <Text style={{ color: theme.muted, fontSize: 12, marginTop: 4 }}>Device ID: {deviceId}</Text>
        <Text style={{ color: theme.muted, fontSize: 12, marginTop: 2 }}>API Endpoint: {API_BASE_URL}</Text>
        <TouchableOpacity style={styles.outlineBtn} onPress={() => void handleSync()}>
          <Text style={{ color: BRAND.primary, fontWeight: '700' }}>Force Sync Offline Punches</Text>
        </TouchableOpacity>
      </View>

      <TouchableOpacity style={styles.logoutBtn} onPress={() => void logout()}>
        <Text style={{ color: '#FFFFFF', fontWeight: '700', fontSize: 15 }}>Sign Out</Text>
      </TouchableOpacity>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderRadius: 18, borderWidth: 1, padding: 18, marginBottom: 14 },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  outlineBtn: { borderWidth: 1.5, borderColor: BRAND.primary, borderRadius: 12, paddingVertical: 12, alignItems: 'center', marginTop: 14 },
  logoutBtn: { backgroundColor: BRAND.rose, borderRadius: 14, paddingVertical: 15, alignItems: 'center', marginTop: 8 },
});
