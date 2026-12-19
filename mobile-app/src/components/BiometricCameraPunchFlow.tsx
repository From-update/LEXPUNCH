import React, { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';
import { CameraView, useCameraPermissions } from 'expo-camera';
import * as Crypto from 'expo-crypto';
import * as Location from 'expo-location';
import NetInfo from '@react-native-community/netinfo';
import { Ionicons } from '@expo/vector-icons';
import { useAuth } from '../context/AuthContext';
import { mapPunchErrorMessage, mobileApi } from '../services/api';
import {
  checkCameraAlignment,
  pickOptimalCameraPictureSize,
  type CameraAlignmentResult,
} from '../services/cameraHelper';
import { enqueueOfflinePunch } from '../services/offlineQueue';
import { BRAND } from '../theme';

type PunchMode = 'CHECK_IN' | 'CHECK_OUT' | 'VERIFY_ONLY';

export function BiometricCameraPunchFlow({
  mode,
  onCompleted,
}: {
  mode: PunchMode;
  onCompleted: () => void;
}) {
  const { deviceId, theme } = useAuth();
  const [camPerm, requestCamPerm] = useCameraPermissions();
  const cameraRef = useRef<CameraView | null>(null);

  const [locPermissionGranted, setLocPermissionGranted] = useState<boolean | null>(null);
  const [coords, setCoords] = useState<{
    latitude: number;
    longitude: number;
    accuracy: number;
    mocked: boolean;
  } | null>(null);

  const [busy, setBusy] = useState(false);
  const [checkingAlign, setCheckingAlign] = useState(false);
  const [alignment, setAlignment] = useState<CameraAlignmentResult | null>(null);
  const [pictureSize, setPictureSize] = useState<string | undefined>(undefined);
  const [focusKey, setFocusKey] = useState<'on' | 'off'>('off');
  const [portraitFocus, setPortraitFocus] = useState(true);
  const [stepLabel, setStepLabel] = useState('');
  const [errorCode, setErrorCode] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [exceptionReason, setExceptionReason] = useState('');
  const [showExceptionBox, setShowExceptionBox] = useState(false);
  const [lastFrames, setLastFrames] = useState<string[]>([]);

  useEffect(() => {
    const prepPermissions = async () => {
      if (!camPerm?.granted) {
        await requestCamPerm();
      }
      if (mode !== 'VERIFY_ONLY') {
        const loc = await Location.requestForegroundPermissionsAsync();
        setLocPermissionGranted(loc.status === 'granted');
        if (loc.status === 'granted') {
          try {
            const pos = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.High });
            setCoords({
              latitude: pos.coords.latitude,
              longitude: pos.coords.longitude,
              accuracy: pos.coords.accuracy ?? 50,
              mocked: Boolean((pos as { mocked?: boolean }).mocked),
            });
          } catch {
            setErrorCode('GPS_UNAVAILABLE');
            setErrorMsg('Unable to read GPS signal. Move near an open area and retry.');
          }
        }
      }
    };
    void prepPermissions();
  }, []);

  const handleCameraReady = () => {
    void pickOptimalCameraPictureSize(cameraRef.current).then((sz) => {
      if (sz) setPictureSize(sz);
    });
  };

  const handleCheckAlignment = async () => {
    setErrorCode('');
    setErrorMsg('');
    setCheckingAlign(true);
    setFocusKey('on');
    setTimeout(() => setFocusKey('off'), 250);
    try {
      const res = await checkCameraAlignment(cameraRef.current);
      setAlignment(res);
    } catch (err) {
      setErrorMsg(mapPunchErrorMessage(err).message);
    } finally {
      setCheckingAlign(false);
    }
  };

  const captureThreeFrames = async (): Promise<string[]> => {
    if (!cameraRef.current) return [];
    const frames: string[] = [];
    for (let i = 0; i < 3; i++) {
      setStepLabel(
        i === 0 ? 'Step 1/3: Hold steady...' : i === 1 ? 'Step 2/3: Blink naturally...' : 'Step 3/3: Slight movement...'
      );
      const pic = await cameraRef.current.takePictureAsync({ base64: true, quality: 0.65, shutterSound: false });
      if (pic?.base64) frames.push(pic.base64);
      await new Promise((r) => setTimeout(r, 350));
    }
    return frames;
  };

  const handleSubmit = async (retryWithException = false) => {
    setErrorCode('');
    setErrorMsg('');

    if (!camPerm?.granted) {
      const r = await requestCamPerm();
      if (!r.granted) {
        setErrorCode('CAMERA_PERMISSION_DENIED');
        setErrorMsg('Camera permission denied. Enable front camera access to verify your attendance.');
        return;
      }
    }

    let currentLoc = coords;
    if (mode !== 'VERIFY_ONLY') {
      if (!locPermissionGranted) {
        const loc = await Location.requestForegroundPermissionsAsync();
        if (loc.status !== 'granted') {
          setErrorCode('LOCATION_PERMISSION_DENIED');
          setErrorMsg('Location permission denied. GPS validation is required for attendance punching.');
          return;
        }
        setLocPermissionGranted(true);
      }
      if (!currentLoc) {
        setStepLabel('Acquiring GPS coordinates...');
        try {
          const pos = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.High });
          currentLoc = {
            latitude: pos.coords.latitude,
            longitude: pos.coords.longitude,
            accuracy: pos.coords.accuracy ?? 50,
            mocked: Boolean((pos as { mocked?: boolean }).mocked),
          };
          setCoords(currentLoc);
        } catch {
          setErrorCode('GPS_UNAVAILABLE');
          setErrorMsg('GPS unavailable. Ensure device location services are turned on.');
          return;
        }
      }
    }

    setBusy(true);
    let capturedFrames = lastFrames;
    try {
      if (!retryWithException || capturedFrames.length === 0) {
        capturedFrames = await captureThreeFrames();
        setLastFrames(capturedFrames);
      }
      if (capturedFrames.length === 0) {
        setErrorCode('CAMERA_CAPTURE_FAILED');
        setErrorMsg('Failed to capture camera frames. Please retry.');
        return;
      }

      if (mode === 'VERIFY_ONLY') {
        setStepLabel('Verifying face & liveness...');
        const res = await mobileApi.post('/face/verify', {
          probeFramesB64: capturedFrames,
          challengeType: 'HEAD_MOTION_OR_BLINK',
        });
        const v = res.data.data;
        Alert.alert(
          v.matched ? 'Face Verified' : 'Verification Result',
          `${v.message}\nConfidence: ${Math.round((v.confidence || 0) * 100)}%`
        );
        onCompleted();
        return;
      }

      const idempotencyKey = Crypto.randomUUID();
      const net = await NetInfo.fetch();
      if (!net.isConnected || net.isInternetReachable === false) {
        await enqueueOfflinePunch({
          idempotencyKey,
          punchType: mode,
          clientCapturedAt: new Date().toISOString(),
          latitude: currentLoc!.latitude,
          longitude: currentLoc!.longitude,
          gpsAccuracyMeters: currentLoc!.accuracy,
          mockLocationDetected: currentLoc!.mocked,
          deviceIdentifier: deviceId,
          framesB64: capturedFrames,
          notes: exceptionReason || 'Offline punch captured without network connectivity',
        });
        Alert.alert(
          'Saved Offline Securely',
          'No internet connection detected. Your encrypted punch has been queued and will sync automatically when connectivity returns (marked Pending / Under Review until server validation).',
          [{ text: 'OK', onPress: onCompleted }]
        );
        return;
      }

      setStepLabel('Validating face, liveness & geofence...');
      const endpoint = mode === 'CHECK_IN' ? '/attendance/check-in' : '/attendance/check-out';
      const res = await mobileApi.post(endpoint, {
        idempotencyKey,
        framesB64: capturedFrames,
        latitude: currentLoc!.latitude,
        longitude: currentLoc!.longitude,
        gpsAccuracyMeters: currentLoc!.accuracy,
        mockLocationDetected: currentLoc!.mocked,
        deviceIdentifier: deviceId,
        challengeType: 'HEAD_MOTION_OR_BLINK',
        exceptionReason: retryWithException ? exceptionReason : undefined,
      });

      const d = res.data.data;
      Alert.alert(
        mode === 'CHECK_IN' ? 'Check-In Recorded' : 'Check-Out Recorded',
        `${d.message}\nServer Time: ${d.localTimestamp}\nStatus: ${d.approvalStatus}`,
        [{ text: 'OK', onPress: onCompleted }]
      );
    } catch (err) {
      const mapped = mapPunchErrorMessage(err);
      setErrorCode(mapped.code);
      setErrorMsg(mapped.message);

      if (mapped.code === 'OUTSIDE_GEOFENCE_REASON_REQUIRED') {
        setShowExceptionBox(true);
      } else if (mapped.code === 'NETWORK_FAILURE' && currentLoc && capturedFrames.length > 0) {
        await enqueueOfflinePunch({
          idempotencyKey: Crypto.randomUUID(),
          punchType: mode === 'CHECK_OUT' ? 'CHECK_OUT' : 'CHECK_IN',
          clientCapturedAt: new Date().toISOString(),
          latitude: currentLoc.latitude,
          longitude: currentLoc.longitude,
          gpsAccuracyMeters: currentLoc.accuracy,
          mockLocationDetected: currentLoc.mocked,
          deviceIdentifier: deviceId,
          framesB64: capturedFrames,
          notes: 'Queued automatically after network request failure',
        });
        Alert.alert('Queued Offline', 'Server unreachable. Encrypted punch saved locally for automatic sync.');
        onCompleted();
      }
    } finally {
      setBusy(false);
      setStepLabel('');
    }
  };

  const submitManualFallback = async () => {
    if (!exceptionReason.trim()) {
      setErrorMsg('Please enter a reason for manual attendance fallback.');
      return;
    }
    setBusy(true);
    try {
      await mobileApi.post('/attendance/manual-request', {
        punchType: mode === 'CHECK_OUT' ? 'CHECK_OUT' : 'CHECK_IN',
        requestedTimestamp: new Date().toISOString(),
        reason: exceptionReason.trim(),
        failureContext: errorCode || 'MANUAL_FALLBACK',
        latitude: coords?.latitude,
        longitude: coords?.longitude,
      });
      Alert.alert('Manual Request Submitted', 'Your attendance exception request has been sent to HR/Manager for approval.', [
        { text: 'Done', onPress: onCompleted },
      ]);
    } catch (err) {
      setErrorMsg(mapPunchErrorMessage(err).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <ScrollView style={[styles.container, { backgroundColor: theme.bg }]} contentContainerStyle={{ padding: 18 }}>
      <View style={[styles.card, { backgroundColor: theme.card, borderColor: theme.border }]}>
        <Text style={[styles.title, { color: theme.text }]}>
          {mode === 'CHECK_IN' ? 'Verified Check-In' : mode === 'CHECK_OUT' ? 'Verified Check-Out' : 'Face & Liveness Verification'}
        </Text>
        <Text style={{ color: theme.muted, fontSize: 13, marginBottom: 14 }}>
          Center your face inside the purple oval and blink naturally while 3 live frames are captured.
        </Text>

        {camPerm?.granted ? (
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
                styles.oval,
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
        ) : (
          <View style={styles.permBox}>
            <Ionicons name="videocam-off-outline" size={36} color={BRAND.rose} />
            <Text style={{ color: theme.text, marginTop: 8, textAlign: 'center' }}>
              Front camera permission is required.
            </Text>
            <TouchableOpacity style={styles.smallBtn} onPress={() => void requestCamPerm()}>
              <Text style={{ color: '#fff', fontWeight: '600' }}>Grant Camera Access</Text>
            </TouchableOpacity>
          </View>
        )}

        {mode !== 'VERIFY_ONLY' && (
          <View style={styles.gpsBar}>
            <Ionicons name="location" size={16} color={coords ? BRAND.emerald : BRAND.amber} />
            <Text style={{ fontSize: 12, color: theme.muted }}>
              {coords
                ? `GPS Locked (±${Math.round(coords.accuracy)}m)${coords.mocked ? ' · MOCK FLAG' : ''}`
                : 'Waiting for GPS location...'}
            </Text>
          </View>
        )}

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

        {stepLabel ? <Text style={styles.stepText}>{stepLabel}</Text> : null}

        {errorMsg ? (
          <View style={styles.errBox}>
            <Text style={styles.errText}>{errorMsg}</Text>
            {errorCode && errorCode !== 'CAMERA_PERMISSION_DENIED' && errorCode !== 'LOCATION_PERMISSION_DENIED' && errorCode !== 'OUTSIDE_GEOFENCE_REASON_REQUIRED' && (
              <TouchableOpacity onPress={() => setShowExceptionBox(true)} style={{ marginTop: 8 }}>
                <Text style={{ color: BRAND.secondary, fontWeight: '700', fontSize: 12 }}>
                  Submit Manual Attendance Alternative →
                </Text>
              </TouchableOpacity>
            )}
          </View>
        ) : null}

        {showExceptionBox && mode !== 'VERIFY_ONLY' && (
          <View style={{ marginTop: 12 }}>
            <Text style={{ color: theme.text, fontSize: 12, fontWeight: '600', marginBottom: 6 }}>
              Exception / Manual Attendance Reason
            </Text>
            <TextInput
              multiline
              numberOfLines={2}
              placeholder="Explain outside-radius visit or verification failure..."
              placeholderTextColor={theme.muted}
              value={exceptionReason}
              onChangeText={setExceptionReason}
              style={[styles.input, { color: theme.text, borderColor: theme.border }]}
            />
            <View style={{ flexDirection: 'row', gap: 10, marginTop: 10 }}>
              {errorCode === 'OUTSIDE_GEOFENCE_REASON_REQUIRED' ? (
                <TouchableOpacity style={[styles.btn, { flex: 1, marginTop: 0 }]} disabled={busy} onPress={() => void handleSubmit(true)}>
                  <Text style={styles.btnText}>Submit with Exception</Text>
                </TouchableOpacity>
              ) : (
                <TouchableOpacity style={[styles.btn, { flex: 1, marginTop: 0 }]} disabled={busy} onPress={() => void submitManualFallback()}>
                  <Text style={styles.btnText}>Send Manual Request</Text>
                </TouchableOpacity>
              )}
            </View>
          </View>
        )}

        {camPerm?.granted && (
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
        )}

        <TouchableOpacity
          style={[styles.btn, (busy || checkingAlign) && { opacity: 0.6 }]}
          disabled={busy || checkingAlign}
          onPress={() => void handleSubmit(false)}
        >
          {busy ? (
            <ActivityIndicator color="#FFFFFF" />
          ) : (
            <Text style={styles.btnText}>
              {mode === 'CHECK_IN' ? 'Capture & Check In' : mode === 'CHECK_OUT' ? 'Capture & Check Out' : 'Run Face Verification'}
            </Text>
          )}
        </TouchableOpacity>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  card: { borderRadius: 22, borderWidth: 1, padding: 20 },
  title: { fontSize: 19, fontWeight: '700', marginBottom: 6 },
  cameraWrap: { height: 330, borderRadius: 18, overflow: 'hidden', backgroundColor: '#000', position: 'relative' },
  camera: { flex: 1 },
  oval: {
    position: 'absolute', top: 36, left: '20%', right: '20%', bottom: 36,
    borderRadius: 120, borderWidth: 3, borderColor: BRAND.accent, borderStyle: 'dashed',
  },
  focusBox: { position: 'absolute', borderWidth: 2, borderRadius: 16 },
  focusPill: {
    position: 'absolute', top: 10, right: 10, flexDirection: 'row', alignItems: 'center', gap: 5,
    backgroundColor: 'rgba(23,21,29,0.72)', paddingHorizontal: 10, paddingVertical: 6, borderRadius: 999,
  },
  permBox: { height: 220, borderRadius: 18, alignItems: 'center', justifyContent: 'center', backgroundColor: 'rgba(171,44,179,0.06)', padding: 20 },
  smallBtn: { backgroundColor: BRAND.primary, paddingHorizontal: 16, paddingVertical: 10, borderRadius: 10, marginTop: 12 },
  gpsBar: { flexDirection: 'row', alignItems: 'center', gap: 6, marginTop: 12 },
  stepText: { color: BRAND.primary, fontWeight: '600', textAlign: 'center', marginTop: 10 },
  errBox: { backgroundColor: '#FEF2F2', borderRadius: 12, padding: 12, marginTop: 12 },
  errText: { color: '#B91C1C', fontSize: 13 },
  input: { borderWidth: 1, borderRadius: 12, padding: 10, fontSize: 13 },
  secondaryBtn: { borderWidth: 1.5, borderColor: BRAND.primary, borderRadius: 14, paddingVertical: 12, alignItems: 'center', marginTop: 14 },
  alignPill: { borderRadius: 10, paddingVertical: 8, paddingHorizontal: 12, marginTop: 10 },
  btn: { backgroundColor: BRAND.primary, borderRadius: 14, paddingVertical: 15, alignItems: 'center', marginTop: 12 },
  btnText: { color: '#FFFFFF', fontWeight: '700', fontSize: 15 },
});
