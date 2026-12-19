import React, { useState } from 'react';
import { Image, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useAuth } from '../context/AuthContext';
import { BRAND } from '../theme';

const SLIDES = [
  {
    icon: 'scan-outline' as const,
    title: 'Verified Face Presence',
    body: 'Instant front-camera liveness and encrypted biometric matching ensures every check-in belongs to you.',
  },
  {
    icon: 'location-outline' as const,
    title: 'Smart Office Geofencing',
    body: 'Automatic branch radius and GPS accuracy checks keep workplace presence transparent and compliant.',
  },
  {
    icon: 'cloud-offline-outline' as const,
    title: 'Encrypted Offline Queue',
    body: 'No signal at your site? LexPunch securely queues your encrypted punch and syncs automatically when online.',
  },
];

export function OnboardingScreen() {
  const { completeOnboarding, theme } = useAuth();
  const [step, setStep] = useState(0);
  const current = SLIDES[step];

  return (
    <View style={[styles.container, { backgroundColor: theme.bg }]}>
      <View style={styles.top}>
        <Image source={require('../../assets/icon.png')} style={styles.logo} />
        <Text style={[styles.brand, { color: theme.text }]}>
          Lex<Text style={{ color: BRAND.primary }}>Punch</Text>
        </Text>
      </View>

      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <View style={styles.iconWrap}>
          <Ionicons name={current.icon} size={48} color={BRAND.primary} />
        </View>
        <Text style={[styles.title, { color: theme.text }]}>{current.title}</Text>
        <Text style={[styles.body, { color: theme.muted }]}>{current.body}</Text>

        <View style={styles.dots}>
          {SLIDES.map((_, i) => (
            <View
              key={i}
              style={[
                styles.dot,
                { backgroundColor: i === step ? BRAND.primary : theme.border, width: i === step ? 22 : 8 },
              ]}
            />
          ))}
        </View>
      </View>

      <View style={styles.actions}>
        {step < SLIDES.length - 1 ? (
          <>
            <TouchableOpacity onPress={() => void completeOnboarding()}>
              <Text style={{ color: theme.muted, fontWeight: '600' }}>Skip</Text>
            </TouchableOpacity>
            <TouchableOpacity style={styles.primaryBtn} onPress={() => setStep((s) => s + 1)}>
              <Text style={styles.primaryText}>Next</Text>
            </TouchableOpacity>
          </>
        ) : (
          <TouchableOpacity style={[styles.primaryBtn, { flex: 1 }]} onPress={() => void completeOnboarding()}>
            <Text style={styles.primaryText}>Get Started</Text>
          </TouchableOpacity>
        )}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: 24, justifyContent: 'space-between' },
  top: { alignItems: 'center', marginTop: 48 },
  logo: { width: 64, height: 64, borderRadius: 18 },
  brand: { fontSize: 22, fontWeight: '700', marginTop: 10 },
  card: { borderRadius: 24, borderWidth: 1, padding: 28, alignItems: 'center' },
  iconWrap: { width: 88, height: 88, borderRadius: 44, backgroundColor: '#FAF5FF', alignItems: 'center', justifyContent: 'center', marginBottom: 20 },
  title: { fontSize: 20, fontWeight: '700', textAlign: 'center' },
  body: { fontSize: 14, textAlign: 'center', marginTop: 10, lineHeight: 21 },
  dots: { flexDirection: 'row', gap: 6, marginTop: 24 },
  dot: { height: 8, borderRadius: 4 },
  actions: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 24 },
  primaryBtn: { backgroundColor: BRAND.primary, paddingVertical: 14, paddingHorizontal: 28, borderRadius: 14, alignItems: 'center' },
  primaryText: { color: '#FFFFFF', fontWeight: '700', fontSize: 15 },
});
