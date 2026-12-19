import React, { useCallback, useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import { useAuth } from '../context/AuthContext';
import { mobileApi } from '../services/api';
import { BRAND } from '../theme';
import type { NotificationItem } from '../types';

export function NotificationsScreen() {
  const { theme } = useAuth();
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await mobileApi.get('/notifications?page=0&size=30');
      setItems(res.data.data.items || []);
    } finally {
      setLoading(false);
    }
  }, []);

  useFocusEffect(
    useCallback(() => {
      void load();
    }, [load])
  );

  const markRead = async (id: string) => {
    await mobileApi.patch(`/notifications/${id}/read`);
    await load();
  };

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: theme.bg }]}
      contentContainerStyle={{ padding: 16 }}
      refreshControl={<RefreshControl refreshing={loading} onRefresh={() => void load()} />}
    >
      {items.length === 0 ? (
        <Text style={{ color: theme.muted, textAlign: 'center', marginTop: 32 }}>No notifications yet.</Text>
      ) : (
        items.map((n) => (
          <TouchableOpacity
            key={n.id}
            onPress={() => !n.read && void markRead(n.id)}
            style={[
              styles.card,
              {
                backgroundColor: theme.card,
                borderColor: n.read ? theme.border : BRAND.primary,
                borderLeftWidth: n.read ? 1 : 4,
              },
            ]}
          >
            <Text style={{ color: BRAND.primary, fontSize: 10, fontWeight: '700' }}>{n.category}</Text>
            <Text style={{ color: theme.text, fontWeight: '700', fontSize: 15, marginTop: 4 }}>{n.title}</Text>
            <Text style={{ color: theme.muted, fontSize: 13, marginTop: 4 }}>{n.body}</Text>
            <Text style={{ color: theme.muted, fontSize: 11, marginTop: 6 }}>{new Date(n.createdAt).toLocaleString()}</Text>
          </TouchableOpacity>
        ))
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderWidth: 1, borderRadius: 16, padding: 14, marginBottom: 10 },
});
