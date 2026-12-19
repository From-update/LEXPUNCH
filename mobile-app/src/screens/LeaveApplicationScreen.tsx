import React, { useEffect, useState } from 'react';
import { ActivityIndicator, Alert, ScrollView, StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import * as DocumentPicker from 'expo-document-picker';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { Ionicons } from '@expo/vector-icons';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import { BRAND } from '../theme';
import type { LeaveTypeItem } from '../types';

export function LeaveApplicationScreen({ navigation }: NativeStackScreenProps<any, 'LeaveApplication'>) {
  const { theme } = useAuth();
  const [types, setTypes] = useState<LeaveTypeItem[]>([]);
  const [selectedTypeId, setSelectedTypeId] = useState('');
  const [startDate, setStartDate] = useState(new Date().toISOString().slice(0, 10));
  const [endDate, setEndDate] = useState(new Date().toISOString().slice(0, 10));
  const [halfDay, setHalfDay] = useState(false);
  const [reason, setReason] = useState('');
  const [doc, setDoc] = useState<DocumentPicker.DocumentPickerAsset | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    mobileApi
      .get('/leave-types')
      .then((res) => {
        const list: LeaveTypeItem[] = res.data.data || [];
        setTypes(list);
        if (list.length > 0) setSelectedTypeId(list[0].id);
      })
      .catch(() => {});
  }, []);

  const pickDoc = async () => {
    const res = await DocumentPicker.getDocumentAsync({
      type: ['application/pdf', 'image/*'],
      copyToCacheDirectory: true,
    });
    if (!res.canceled && res.assets.length > 0) {
      setDoc(res.assets[0]);
    }
  };

  const submit = async () => {
    setError('');
    if (!selectedTypeId || !reason.trim()) {
      setError('Select a leave type and provide a reason.');
      return;
    }
    setBusy(true);
    try {
      const payload = { leaveTypeId: selectedTypeId, startDate, endDate, halfDay, reason: reason.trim() };
      if (doc) {
        const formData = new FormData();
        formData.append('payload', JSON.stringify(payload));
        formData.append('document', {
          uri: doc.uri,
          name: doc.name,
          type: doc.mimeType || 'application/pdf',
        } as unknown as Blob);
        await mobileApi.post('/leaves', formData, { headers: { 'Content-Type': 'multipart/form-data' } });
      } else {
        await mobileApi.post('/leaves', payload);
      }
      Alert.alert('Leave Submitted', 'Your leave request has been sent for manager approval.', [
        { text: 'OK', onPress: () => navigation.navigate('LeaveHistory') },
      ]);
    } catch (err) {
      setError(mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <ScrollView style={[styles.container, { backgroundColor: theme.bg }]} contentContainerStyle={{ padding: 18 }}>
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.title, { color: theme.text }]}>Apply for Leave</Text>

        <Text style={[styles.label, { color: theme.text }]}>Leave Type</Text>
        <View style={styles.chipRow}>
          {types.map((t) => {
            const active = t.id === selectedTypeId;
            return (
              <TouchableOpacity
                key={t.id}
                onPress={() => setSelectedTypeId(t.id)}
                style={[styles.chip, { borderColor: active ? BRAND.primary : theme.border, backgroundColor: active ? BRAND.primary : 'transparent' }]}
              >
                <Text style={{ color: active ? '#FFF' : theme.text, fontWeight: '600', fontSize: 12 }}>{t.name}</Text>
              </TouchableOpacity>
            );
          })}
        </View>

        <Text style={[styles.label, { color: theme.text }]}>Start Date (YYYY-MM-DD)</Text>
        <TextInput value={startDate} onChangeText={setStartDate} style={[styles.input, { color: theme.text, borderColor: theme.border }]} />

        <Text style={[styles.label, { color: theme.text }]}>End Date (YYYY-MM-DD)</Text>
        <TextInput value={endDate} onChangeText={setEndDate} style={[styles.input, { color: theme.text, borderColor: theme.border }]} />

        <TouchableOpacity style={styles.checkRow} onPress={() => setHalfDay((v) => !v)}>
          <Ionicons name={halfDay ? 'checkbox' : 'square-outline'} size={22} color={BRAND.primary} />
          <Text style={{ color: theme.text, fontSize: 13 }}>Half-day leave</Text>
        </TouchableOpacity>

        <Text style={[styles.label, { color: theme.text }]}>Reason</Text>
        <TextInput
          multiline
          numberOfLines={3}
          placeholder="Explain leave purpose..."
          placeholderTextColor={theme.muted}
          value={reason}
          onChangeText={setReason}
          style={[styles.input, { color: theme.text, borderColor: theme.border, minHeight: 80 }]}
        />

        <TouchableOpacity style={[styles.docBtn, { borderColor: theme.border }]} onPress={() => void pickDoc()}>
          <Ionicons name="attach-outline" size={20} color={BRAND.primary} />
          <Text style={{ color: theme.text, fontSize: 13 }}>
            {doc ? `Attached: ${doc.name}` : 'Attach supporting document (optional)'}
          </Text>
        </TouchableOpacity>

        {error ? <Text style={styles.err}>{error}</Text> : null}

        <TouchableOpacity style={styles.btn} disabled={busy} onPress={() => void submit()}>
          {busy ? <ActivityIndicator color="#FFF" /> : <Text style={styles.btnText}>Submit Leave Request</Text>}
        </TouchableOpacity>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderRadius: 20, borderWidth: 1, padding: 20 },
  title: { fontSize: 19, fontWeight: '700', marginBottom: 14 },
  label: { fontSize: 12, fontWeight: '600', marginBottom: 6, marginTop: 12 },
  chipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { borderWidth: 1, borderRadius: 20, paddingHorizontal: 14, paddingVertical: 8 },
  input: { borderWidth: 1, borderRadius: 12, paddingHorizontal: 12, paddingVertical: 10, fontSize: 14 },
  checkRow: { flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: 14 },
  docBtn: { borderWidth: 1, borderStyle: 'dashed', borderRadius: 12, padding: 14, flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: 14 },
  btn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 15, alignItems: 'center', marginTop: 18 },
  btnText: { color: '#FFFFFF', fontWeight: '700', fontSize: 15 },
  err: { color: '#DC2626', marginTop: 10, fontSize: 13 },
});
