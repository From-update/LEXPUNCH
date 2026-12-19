import React from 'react';
import { Image, StyleSheet, Text, View } from 'react-native';
import { BRAND } from '../theme';

export function BrandHeader({ subtitle }: { subtitle?: string }) {
  return (
    <View style={styles.row}>
      <Image source={require('../../assets/icon.png')} style={styles.logo} />
      <View>
        <Text style={styles.title}>
          Lex<Text style={{ color: BRAND.primary }}>Punch</Text>
        </Text>
        <Text style={styles.sub}>{subtitle || 'Smart Attendance. Verified Presence.'}</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  logo: { width: 44, height: 44, borderRadius: 12 },
  title: { fontSize: 20, fontWeight: '700', color: '#17151D' },
  sub: { fontSize: 12, color: '#64748B' },
});
