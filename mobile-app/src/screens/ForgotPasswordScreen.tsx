import React, { useState } from 'react';
import { StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import { BRAND } from '../theme';

type Props = NativeStackScreenProps<any, 'ForgotPassword'>;

export function ForgotPasswordScreen({ navigation }: Props) {
  const { theme } = useAuth();
  const [email, setEmail] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');

  const submit = async () => {
    setError('');
    setMessage('');
    if (!email.trim()) {
      setError('Enter your registered work email.');
      return;
    }
    setBusy(true);
    try {
      await mobileApi.post('/auth/forgot-password', { email: email.trim() });
      setMessage('If your email is registered, password reset instructions have been sent.');
    } catch (err) {
      setError(mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <View style={[styles.container, { backgroundColor: theme.bg }]}>
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.title, { color: theme.text }]}>Recover Password</Text>
        <Text style={[styles.sub, { color: theme.muted }]}>
          We will send reset instructions to your registered email address.
        </Text>

        {error ? <Text style={styles.err}>{error}</Text> : null}
        {message ? <Text style={styles.ok}>{message}</Text> : null}

        <TextInput
          autoCapitalize="none"
          keyboardType="email-address"
          placeholder="employee@company.com"
          placeholderTextColor={theme.muted}
          value={email}
          onChangeText={setEmail}
          style={[styles.input, { color: theme.text, borderColor: theme.border, backgroundColor: theme.bg }]}
        />

        <TouchableOpacity style={styles.btn} disabled={busy} onPress={() => void submit()}>
          <Text style={styles.btnText}>{busy ? 'Sending...' : 'Request Reset'}</Text>
        </TouchableOpacity>

        <TouchableOpacity style={{ marginTop: 16, alignItems: 'center' }} onPress={() => navigation.goBack()}>
          <Text style={{ color: BRAND.primary, fontWeight: '600' }}>Back to Sign In</Text>
        </TouchableOpacity>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: 'center', padding: 24 },
  card: { borderRadius: 24, borderWidth: 1, padding: 24 },
  title: { fontSize: 20, fontWeight: '700' },
  sub: { fontSize: 13, marginTop: 6, marginBottom: 18 },
  input: { borderWidth: 1, borderRadius: 12, paddingHorizontal: 14, paddingVertical: 12, fontSize: 15 },
  btn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 14, alignItems: 'center', marginTop: 18 },
  btnText: { color: '#FFFFFF', fontWeight: '700' },
  err: { color: '#DC2626', marginBottom: 10, fontSize: 13 },
  ok: { color: '#059669', marginBottom: 10, fontSize: 13 },
});
