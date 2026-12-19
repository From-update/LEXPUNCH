import type { CameraView } from 'expo-camera';
import { mobileApi } from './api';

export interface CameraAlignmentResult {
  passed: boolean;
  detectionConfidence: number;
  message: string;
  tone: 'good' | 'warn' | 'bad';
  bbox?: { x: number; y: number; w: number; h: number } | null;
}

const ALIGNMENT_HINTS: Record<string, string> = {
  NO_FACE_DETECTED: 'No face detected. Center your face inside the oval.',
  MULTIPLE_FACES_DETECTED: 'Multiple faces detected. Ensure only you are in frame.',
  LOW_DETECTION_CONFIDENCE: 'Adjust lighting and face the front camera directly.',
  FACE_TOO_SMALL: 'Move closer to the camera.',
  IMAGE_TOO_BLURRY: 'Hold your phone steady — image is slightly blurry.',
  IMAGE_TOO_DARK: 'Lighting is too dark. Move to a brighter area.',
  IMAGE_OVEREXPOSED: 'Too bright behind you. Avoid harsh backlight.',
  LOW_CONTRAST: 'Low contrast. Improve even front lighting.',
  EXTREME_HEAD_POSE: 'Look straight at the front camera.',
};

/**
 * Selects a compact >= 480p resolution on Android cameras so YuNet receives clean
 * undistorted portraits and 3-frame captures transfer quickly over Wi-Fi/mobile networks.
 */
export async function pickOptimalCameraPictureSize(camera: CameraView | null): Promise<string | undefined> {
  if (!camera || typeof camera.getAvailablePictureSizesAsync !== 'function') {
    return undefined;
  }
  try {
    const sizes = await camera.getAvailablePictureSizesAsync();
    const parsed = sizes
      .map((raw) => {
        const [wStr, hStr] = raw.split('x');
        const w = Number(wStr);
        const h = Number(hStr);
        return Number.isFinite(w) && Number.isFinite(h) && w > 0 && h > 0
          ? { raw, w, h, area: w * h, minDim: Math.min(w, h), maxDim: Math.max(w, h) }
          : null;
      })
      .filter((x): x is NonNullable<typeof x> => x !== null)
      .sort((a, b) => a.area - b.area);

    const ideal = parsed.find((s) => s.minDim >= 480 && s.maxDim >= 640);
    return ideal?.raw || parsed[0]?.raw;
  } catch {
    return undefined;
  }
}

export async function checkCameraAlignment(camera: CameraView | null): Promise<CameraAlignmentResult> {
  if (!camera) {
    return { passed: false, detectionConfidence: 0, message: 'Camera preview is not ready yet.', tone: 'warn' };
  }
  const photo = await camera.takePictureAsync({ base64: true, quality: 0.65, shutterSound: false });
  if (!photo?.base64) {
    return { passed: false, detectionConfidence: 0, message: 'Unable to capture preview frame.', tone: 'warn' };
  }
  const res = await mobileApi.post('/face/quality', { framesB64: [photo.base64] });
  const q = res.data.data as {
    faceCount: number;
    detectionConfidence: number;
    passed: boolean;
    issues: string[];
    bboxX?: number | null;
    bboxY?: number | null;
    bboxW?: number | null;
    bboxH?: number | null;
  };
  const bbox =
    q.bboxW && q.bboxH && q.bboxX != null && q.bboxY != null
      ? { x: q.bboxX, y: q.bboxY, w: q.bboxW, h: q.bboxH }
      : null;
  if (q.passed) {
    return {
      passed: true,
      detectionConfidence: q.detectionConfidence,
      message: `Accurate Face Detected · ${Math.round(q.detectionConfidence * 100)}% · Sharp & Ready`,
      tone: 'good',
      bbox,
    };
  }
  const issue = q.issues?.[0];
  return {
    passed: false,
    detectionConfidence: q.detectionConfidence || 0,
    message: (issue && ALIGNMENT_HINTS[issue]) || 'Position your face inside the oval.',
    tone: q.faceCount > 1 ? 'bad' : 'warn',
    bbox,
  };
}
