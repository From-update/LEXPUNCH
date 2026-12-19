import React, { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Alert, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { CameraView, useCameraPermissions } from 'expo-camera';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { Ionicons } from '@expo/vector-icons';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import {
  checkCameraAlignment,
  pickOptimalCameraPictureSize,
  type CameraAlignmentResult,
} from '../services/cameraHelper';
import { BRAND } from '../theme';

type Props = NativeStackScreenProps<any, 'FaceEnrollment'>;

export function FaceEnrollmentScreen({ navigation }: Props) {
  const { refreshProfile, theme } = useAuth();
  const [permission, requestPermission] = useCameraPermissions();
  const cameraRef = useRef<CameraView | null>(null);

  const [noticeText, setNoticeText] = useState(
    'LexPunch generates a non-reversible encrypted facial template solely for attendance verification. Raw photos are discarded immediately.'
  );
  const [consentVersion, setConsentVersion] = useState('v1.0');
  const [consentAccepted, setConsentAccepted] = useState(false);
  const [step, setStep] = useState<'consent' | 'capture'>('consent');
  const [busy, setBusy] = useState(false);
  const [checkingAlign, setCheckingAlign] = useState(false);
  const [alignment, setAlignment] = useState<CameraAlignmentResult | null>(null);
  const [pictureSize, setPictureSize] = useState<string | undefined>(undefined);
  const [focusKey, setFocusKey] = useState<'on' | 'off'>('off');
  const [portraitFocus, setPortraitFocus] = useState(true);
  const [statusMsg, setStatusMsg] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    mobileApi
      .get('/face/notice')
      .then((res) => {
        setNoticeText(res.data.data.noticeText);
        setConsentVersion(res.data.data.consentVersion);
      })
      .catch(() => {});
  }, []);

  const startCapture = async () => {
    if (!consentAccepted) {
      setError('Please read and accept the biometric notice to proceed.');
      return;
    }
    setError('');
    setBusy(true);
    try {
      await mobileApi.post('/face/consent', { consentGiven: true, consentVersion });
      const perm = permission?.granted ? permission : await requestPermission();
      if (!perm?.granted) {
        setError('Camera permission denied. Enable camera access in settings to enroll your face.');
        return;
      }
      setStep('capture');
    } catch (err) {
      setError(mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
    }
  };

  const handleCameraReady = () => {
    void pickOptimalCameraPictureSize(cameraRef.current).then((sz) => {
      if (sz) setPictureSize(sz);
    });
  };

  const handleCheckAlignment = async () => {
    setError('');
    setCheckingAlign(true);
    setFocusKey('on');
    setTimeout(() => setFocusKey('off'), 250);
    try {
      const res = await checkCameraAlignment(cameraRef.current);
      setAlignment(res);
    } catch (err) {
      setError(mapPunchErrorMessage(err).message);
    } finally {
      setCheckingAlign(false);
    }
  };

  const captureAndEnroll = async () => {
    if (!cameraRef.current) return;
    setError('');
    setBusy(true);
    try {
      const framesB64: string[] = [];
      for (let i = 0; i < 3; i++) {
        setStatusMsg(i === 0 ? 'Look straight at camera...' : i === 1 ? 'Blink naturally...' : 'Turn slightly...');
        const photo = await cameraRef.current.takePictureAsync({ base64: true, quality: 0.65, shutterSound: false });
        if (photo?.base64) framesB64.push(photo.base64);
        await new Promise((r) => setTimeout(r, 350));
      }
      setStatusMsg('Extracting encrypted biometric template...');
      const res = await mobileApi.post('/face/enrollment', {
        framesB64,
        challengeType: 'HEAD_MOTION_OR_BLINK',
      });
      await refreshProfile();
      Alert.alert('Face Enrolled', res.data.data.message || 'Your encrypted face template is active.', [
        { text: 'Done', onPress: () => navigation.goBack() },
      ]);
    } catch (err) {
      setError(mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
      setStatusMsg('');
    }
  };

  return (
    <ScrollView style={[styles.container, { backgroundColor: theme.bg }]} contentContainerStyle={{ padding: 20 }}>
      {step === 'consent' ? (
        <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
          <Ionicons name="shield-checkmark" size={40} color={BRAND.primary} />
          <Text style={[styles.title, { color: theme.text }]}>Biometric Processing Notice & Consent</Text>
          <Text style={[styles.notice, { color: theme.muted }]}>{noticeText}</Text>

          <TouchableOpacity
            style={styles.checkRow}
            onPress={() => setConsentAccepted((v) => !v)}
          >
            <Ionicons
              name={consentAccepted ? 'checkbox' : 'square-outline'}
              size={24}
              color={BRAND.primary}
            />
            <Text style={{ flex: 1, color: theme.text, fontSize: 13 }}>
              I explicitly consent to LexPunch generating and encrypting my facial geometry template for attendance verification.
            </Text>
          </TouchableOpacity>

          {error ? <Text style={styles.err}>{error}</Text> : null}

          <TouchableOpacity style={styles.btn} disabled={busy} onPress={() => void startCapture()}>
            {busy ? <ActivityIndicator color="#FFFFFF" /> : <Text style={styles.btnText}>Accept & Continue to Camera</Text>}
          </TouchableOpacity>
        </View>
      ) : (
        <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
          <Text style={[styles.title, { color: theme.text }]}>Live Face Enrollment</Text>
          <Text style={{ color: theme.muted, fontSize: 13, marginBottom: 14 }}>
            Position your face inside the frame, blink naturally, and tap Enroll.
          </Text>

          <View style={styles.cameraWrap}>
            <CameraView
              ref={cameraRef}
              style={styles.camera}
              facing="front"
              autofocus={focusKey}
              zoom={portraitFocus ? 0.08 : 0}
              pictureSize={pictureSize}
              onCameraReady={handleCameraReady}
            />
            {alignment?.bbox ? (
              <View
                pointerEvents="none"
                style={[
                  styles.focusBox,
                  {
                    left: `${Math.max(0, Math.min(100, (1 - (alignment.bbox.x + alignment.bbox.w)) * 100))}%`,
                    top: `${Math.max(0, Math.min(100, alignment.bbox.y * 100))}%`,
                    width: `${Math.max(8, Math.min(100, alignment.bbox.w * 100))}%`,
                    height: `${Math.max(8, Math.min(100, alignment.bbox.h * 100))}%`,
                    borderColor: alignment.passed ? BRAND.emerald : BRAND.amber,
                  },
                ]}
              />
            ) : null}
            <View
              style={[
                styles.ovalGuide,
                alignment?.passed && { borderColor: BRAND.emerald },
                alignment?.tone === 'bad' && { borderColor: BRAND.rose },
              ]}
            />
            <TouchableOpacity
              style={styles.focusPill}
              onPress={() => setPortraitFocus((v) => !v)}
            >
              <Ionicons name="scan-outline" size={14} color="#FFFFFF" />
              <Text style={{ color: '#FFFFFF', fontSize: 11, fontWeight: '600' }}>
                {portraitFocus ? 'Portrait Focus: ON' : 'Portrait Focus: 1x'}
              </Text>
            </TouchableOpacity>
          </View>

          {alignment ? (
            <View
              style={[
                styles.alignPill,
                { backgroundColor: alignment.passed ? '#DCFCE7' : alignment.tone === 'bad' ? '#FEE2E2' : '#FEF3C7' },
              ]}
            >
              <Text
                style={{
                  color: alignment.passed ? '#166534' : alignment.tone === 'bad' ? '#991B1B' : '#92400E',
                  fontSize: 12,
                  fontWeight: '600',
                  textAlign: 'center',
                }}
              >
                {alignment.message}
              </Text>
            </View>
          ) : null}

          {statusMsg ? <Text style={{ color: BRAND.primary, textAlign: 'center', fontWeight: '600', marginTop: 10 }}>{statusMsg}</Text> : null}
          {error ? <Text style={styles.err}>{error}</Text> : null}

          <TouchableOpacity
            style={styles.secondaryBtn}
            disabled={busy || checkingAlign}
            onPress={() => void handleCheckAlignment()}
          >
            {checkingAlign ? (
              <ActivityIndicator color={BRAND.primary} />
            ) : (
              <Text style={{ color: BRAND.primary, fontWeight: '700', fontSize: 13 }}>Check Face Alignment</Text>
            )}
          </TouchableOpacity>

          <TouchableOpacity style={styles.btn} disabled={busy || checkingAlign} onPress={() => void captureAndEnroll()}>
            {busy ? <ActivityIndicator color="#FFFFFF" /> : <Text style={styles.btnText}>Capture 3 Frames & Enroll</Text>}
          </TouchableOpacity>
        </View>
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderRadius: 22, borderWidth: 1, padding: 22 },
  title: { fontSize: 19, fontWeight: '700', marginTop: 10, marginBottom: 10 },
  notice: { fontSize: 13, lineHeight: 20, marginBottom: 18 },
  checkRow: { flexDirection: 'row', alignItems: 'flex-start', gap: 10, marginBottom: 18 },
  cameraWrap: { height: 340, borderRadius: 20, overflow: 'hidden', position: 'relative', backgroundColor: '#000' },
  camera: { flex: 1 },
  ovalGuide: {
    position: 'absolute', top: 40, left: '20%', right: '20%', bottom: 40,
    borderRadius: 120, borderWidth: 3, borderColor: BRAND.accent, borderStyle: 'dashed',
  },
  focusBox: { position: 'absolute', borderWidth: 2, borderRadius: 16 },
  focusPill: {
    position: 'absolute', top: 10, right: 10, flexDirection: 'row', alignItems: 'center', gap: 5,
    backgroundColor: 'rgba(23,21,29,0.72)', paddingHorizontal: 10, paddingVertical: 6, borderRadius: 999,
  },
  btn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 15, alignItems: 'center', marginTop: 10 },
  secondaryBtn: { borderWidth: 1.5, borderColor: BRAND.primary, borderRadius: 14, paddingVertical: 12, alignItems: 'center', marginTop: 14 },
  alignPill: { borderRadius: 10, paddingVertical: 8, paddingHorizontal: 12, marginTop: 10 },
  btnText: { color: '#FFFFFF', fontWeight: '700', fontSize: 15 },
  err: { color: '#DC2626', marginTop: 10, fontSize: 13 },
});
