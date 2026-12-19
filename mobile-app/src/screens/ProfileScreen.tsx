import React, { useState } from 'react';
import { Alert, ScrollView, StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import { BRAND } from '../theme';

export function ProfileScreen() {
  const { user, refreshProfile, theme } = useAuth();
  const navigation = useNavigation<any>();
  const [phone, setPhone] = useState(user?.phone || '');
  const [busy, setBusy] = useState(false);

  const savePhone = async () => {
    setBusy(true);
    try {
      await mobileApi.patch('/employees/me', { phone });
      await refreshProfile();
      Alert.alert('Profile Updated', 'Your contact number has been saved.');
    } catch (err) {
      Alert.alert('Update Failed', mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
    }
  };

  const withdrawConsent = () => {
    Alert.alert(
      'Withdraw Biometric Consent?',
      'This immediately revokes your enrolled face template. You can still use manager-approved manual attendance.',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Revoke Biometrics',
          style: 'destructive',
          onPress: async () => {
            try {
              await mobileApi.post('/face/consent', {
                consentGiven: false,
                consentVersion: 'v1.0',
                withdrawalReason: 'Employee withdrew consent from mobile profile',
              });
              await refreshProfile();
              Alert.alert('Revoked', 'Your biometric template has been revoked.');
            } catch (err) {
              Alert.alert('Error', mapPunchErrorMessage(err).message);
            }
          },
        },
      ]
    );
  };

  return (
    <ScrollView style={[styles.container, { backgroundColor: theme.bg }]} contentContainerStyle={{ padding: 18 }}>
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.name, { color: theme.text }]}>{user?.fullName}</Text>
        <Text style={{ color: theme.muted, fontSize: 13 }}>{user?.email}</Text>
        <Text style={{ color: BRAND.primary, fontWeight: '600', fontSize: 12, marginTop: 4 }}>
          {user?.companyName} · {user?.employeeCode}
        </Text>

        <View style={styles.metaRow}>
          <Text style={{ color: theme.muted, fontSize: 13 }}>Branch: {user?.branchName || '-'}</Text>
          <Text style={{ color: theme.muted, fontSize: 13 }}>Department: {user?.departmentName || '-'}</Text>
          <Text style={{ color: theme.muted, fontSize: 13 }}>Face Status: {user?.faceEnrollmentStatus}</Text>
        </View>

        <Text style={[styles.label, { color: theme.text }]}>Permitted Profile Edit — Phone</Text>
        <TextInput
          value={phone}
          onChangeText={setPhone}
          keyboardType="phone-pad"
          style={[styles.input, { color: theme.text, borderColor: theme.border }]}
        />
        <TouchableOpacity style={styles.btn} disabled={busy} onPress={() => void savePhone()}>
          <Text style={styles.btnText}>{busy ? 'Saving...' : 'Update Phone'}</Text>
        </TouchableOpacity>
      </View>

      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.sectionTitle, { color: theme.text }]}>Biometric Privacy & Preferences</Text>
        <TouchableOpacity style={styles.outlineBtn} onPress={() => navigation.navigate('FaceEnrollment')}>
          <Text style={{ color: BRAND.primary, fontWeight: '700' }}>Update / Re-enroll Face Template</Text>
        </TouchableOpacity>
        {user?.faceEnrollmentStatus === 'ENROLLED' && (
          <TouchableOpacity style={[styles.outlineBtn, { borderColor: BRAND.rose, marginTop: 10 }]} onPress={withdrawConsent}>
            <Text style={{ color: BRAND.rose, fontWeight: '700' }}>Withdraw Consent & Revoke Template</Text>
          </TouchableOpacity>
        )}
        <TouchableOpacity style={[styles.outlineBtn, { borderColor: theme.border, marginTop: 10 }]} onPress={() => navigation.navigate('Settings')}>
          <Text style={{ color: theme.text, fontWeight: '700' }}>App Settings & Offline Queue</Text>
        </TouchableOpacity>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderRadius: 20, borderWidth: 1, padding: 20, marginBottom: 16 },
  name: { fontSize: 20, fontWeight: '700' },
  metaRow: { marginTop: 14, gap: 4, paddingTop: 12, borderTopWidth: 1, borderTopColor: 'rgba(148,163,184,0.2)' },
  label: { fontSize: 12, fontWeight: '600', marginTop: 16, marginBottom: 6 },
  input: { borderWidth: 1, borderRadius: 12, paddingHorizontal: 12, paddingVertical: 10, fontSize: 14 },
  btn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 14, alignItems: 'center', marginTop: 14 },
  btnText: { color: '#FFFFFF', fontWeight: '700' },
  sectionTitle: { fontSize: 16, fontWeight: '700', marginBottom: 12 },
  outlineBtn: { borderWidth: 1.5, borderColor: BRAND.primary, borderRadius: 14, paddingVertical: 13, alignItems: 'center' },
});
