import React from 'react';
import { ActivityIndicator, Image, StyleSheet, Text, View } from 'react-native';
import { BRAND } from '../theme';

export function SplashScreen() {
  return (
    <View style={styles.container}>
      <Image source={require('../../assets/icon.png')} style={styles.logo} />
      <Text style={styles.title}>LexPunch</Text>
      <Text style={styles.tagline}>Smart Attendance. Verified Presence.</Text>
      <ActivityIndicator color="#FFFFFF" size="large" style={{ marginTop: 28 }} />
      <Text style={styles.footer}>LexionTech Solution</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: BRAND.secondary, alignItems: 'center', justifyContent: 'center', padding: 24 },
  logo: { width: 96, height: 96, borderRadius: 24, marginBottom: 16 },
  title: { fontSize: 32, fontWeight: '700', color: '#FFFFFF', letterSpacing: 0.5 },
  tagline: { fontSize: 13, color: '#F5D0FE', marginTop: 6 },
  footer: { position: 'absolute', bottom: 36, fontSize: 12, color: '#E9D5FF', fontWeight: '500' },
});
