import React, { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { BrandHeader } from '../components/BrandHeader';
import { ServerUrlEditor } from '../components/ServerUrlEditor';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage } from '../services/api';
import { BRAND } from '../theme';

type Props = NativeStackScreenProps<any, 'Login'>;

export function LoginScreen({ navigation }: Props) {
  const { login, theme } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const handleLogin = async () => {
    setError('');
    if (!email.trim() || !password) {
      setError('Please enter your work email and password.');
      return;
    }
    setBusy(true);
    try {
      await login(email.trim(), password);
    } catch (err) {
      setError(mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      style={[styles.container, { backgroundColor: theme.bg }]}
    >
      <View style={{ marginBottom: 28 }}>
        <BrandHeader />
      </View>

      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.heading, { color: theme.text }]}>Employee Sign In</Text>
        <Text style={[styles.sub, { color: theme.muted }]}>
          Access your shifts, biometric verification, and attendance logs.
        </Text>

        {error ? (
          <View style={styles.errBox}>
            <Text style={styles.errText}>{error}</Text>
          </View>
        ) : null}

        <Text style={[styles.label, { color: theme.text }]}>Work Email</Text>
        <TextInput
          autoCapitalize="none"
          keyboardType="email-address"
          placeholder="employee@company.com"
          placeholderTextColor={theme.muted}
          value={email}
          onChangeText={setEmail}
          style={[styles.input, { color: theme.text, borderColor: theme.border, backgroundColor: theme.bg }]}
        />

        <Text style={[styles.label, { color: theme.text }]}>Password</Text>
        <TextInput
          secureTextEntry
          placeholder="••••••••"
          placeholderTextColor={theme.muted}
          value={password}
          onChangeText={setPassword}
          style={[styles.input, { color: theme.text, borderColor: theme.border, backgroundColor: theme.bg }]}
        />

        <TouchableOpacity
          style={[styles.btn, busy && { opacity: 0.65 }]}
          disabled={busy}
          onPress={() => void handleLogin()}
        >
          {busy ? <ActivityIndicator color="#FFFFFF" /> : <Text style={styles.btnText}>Sign In</Text>}
        </TouchableOpacity>

        <TouchableOpacity style={styles.forgot} onPress={() => navigation.navigate('ForgotPassword')}>
          <Text style={{ color: BRAND.primary, fontWeight: '600', fontSize: 13 }}>Forgot Password?</Text>
        </TouchableOpacity>

        <ServerUrlEditor compact />
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: 'center', padding: 24 },
  card: { borderRadius: 24, borderWidth: 1, padding: 24 },
  heading: { fontSize: 22, fontWeight: '700' },
  sub: { fontSize: 13, marginTop: 4, marginBottom: 18 },
  label: { fontSize: 12, fontWeight: '600', marginBottom: 6, marginTop: 10 },
  input: { borderWidth: 1, borderRadius: 12, paddingHorizontal: 14, paddingVertical: 12, fontSize: 15 },
  btn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 15, alignItems: 'center', marginTop: 22 },
  btnText: { color: '#FFFFFF', fontWeight: '700', fontSize: 15 },
  forgot: { alignItems: 'center', marginTop: 16 },
  errBox: { backgroundColor: '#FEF2F2', borderRadius: 10, padding: 12, marginBottom: 8 },
  errText: { color: '#B91C1C', fontSize: 13 },
});
