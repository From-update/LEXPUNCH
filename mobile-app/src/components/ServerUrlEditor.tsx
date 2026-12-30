import React, { useState } from 'react';
import { StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import { useAuth } from '../context/AuthContext';
import { BRAND } from '../theme';

/**
 * Compact collapsible editor allowing employees or admins testing the APK
 * to switch between LAN Docker HTTP and a production HTTPS backend URL.
 */
export function ServerUrlEditor({ compact = false }: { compact?: boolean }) {
  const { apiBaseUrl, updateApiBaseUrl, theme } = useAuth();
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState(apiBaseUrl);
  const [err, setErr] = useState('');

  const handleSave = async () => {
    setErr('');
    try {
      const saved = await updateApiBaseUrl(draft);
      setDraft(saved);
      setOpen(false);
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Invalid server URL');
    }
  };

  const handleReset = async () => {
    setErr('');
    const resetUrl = await updateApiBaseUrl(null);
    setDraft(resetUrl);
    setOpen(false);
  };

  return (
    <View style={compact ? styles.compactWrap : styles.wrap}>
      <View style={styles.headerRow}>
        <Text style={[styles.urlLabel, { color: theme.muted }]} numberOfLines={1}>
          Server: {apiBaseUrl}
        </Text>
        <TouchableOpacity
          onPress={() => {
            setDraft(apiBaseUrl);
            setErr('');
            setOpen((prev) => !prev);
          }}
        >
          <Text style={styles.toggleText}>{open ? 'Close' : 'Change'}</Text>
        </TouchableOpacity>
      </View>

      {open ? (
        <View style={styles.editorBox}>
          <TextInput
            autoCapitalize="none"
            autoCorrect={false}
            keyboardType="url"
            placeholder="http://192.168.0.106:8081/api/v1"
            placeholderTextColor={theme.muted}
            value={draft}
            onChangeText={setDraft}
            style={[styles.input, { color: theme.text, borderColor: theme.border, backgroundColor: theme.bg }]}
          />
          {err ? <Text style={styles.err}>{err}</Text> : null}
          <View style={styles.btnRow}>
            <TouchableOpacity style={styles.saveBtn} onPress={() => void handleSave()}>
              <Text style={styles.saveText}>Save URL</Text>
            </TouchableOpacity>
            <TouchableOpacity
              style={[styles.resetBtn, { borderColor: theme.border }]}
              onPress={() => void handleReset()}
            >
              <Text style={{ color: theme.muted, fontWeight: '600', fontSize: 12 }}>Reset Default</Text>
            </TouchableOpacity>
          </View>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { marginTop: 8 },
  compactWrap: { marginTop: 14, paddingTop: 12, borderTopWidth: 1, borderTopColor: 'rgba(148, 163, 184, 0.2)' },
  headerRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  urlLabel: { flex: 1, fontSize: 11 },
  toggleText: { color: BRAND.primary, fontWeight: '700', fontSize: 12 },
  editorBox: { marginTop: 8 },
  input: { borderWidth: 1, borderRadius: 10, paddingHorizontal: 10, paddingVertical: 8, fontSize: 12 },
  err: { color: BRAND.rose, fontSize: 11, marginTop: 4 },
  btnRow: { flexDirection: 'row', gap: 8, marginTop: 8 },
  saveBtn: { backgroundColor: BRAND.primary, borderRadius: 8, paddingHorizontal: 12, paddingVertical: 7 },
  saveText: { color: '#FFFFFF', fontWeight: '700', fontSize: 12 },
  resetBtn: { borderWidth: 1, borderRadius: 8, paddingHorizontal: 12, paddingVertical: 7 },
});
