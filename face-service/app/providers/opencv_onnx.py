import base64
import math
import uuid
import cv2
import numpy as np
import onnxruntime as ort

from app.config import Settings
from app.providers.base import FaceVerificationProvider, ProviderConfigurationError
from app.schemas import (
    EnrollResponse,
    LivenessResult,
    LivenessSessionResponse,
    QualityCheckResponse,
    QualityMetrics,
    VerificationDecision,
    VerifyResponse,
)


def decode_b64_image(data_b64: str) -> np.ndarray:
    """Decode base64 JPEG/PNG (with or without data URL prefix) and normalize oversized phone frames for YuNet."""
    payload = data_b64.split(",", 1)[1] if "," in data_b64 else data_b64
    raw = base64.b64decode(payload, validate=True)
    arr = np.frombuffer(raw, dtype=np.uint8)
    img = cv2.imdecode(arr, cv2.IMREAD_COLOR)
    if img is None or img.size == 0:
        raise ValueError("Invalid or corrupted image payload")
    h, w = img.shape[:2]
    max_edge = 640
    if max(h, w) > max_edge:
        scale = max_edge / float(max(h, w))
        img = cv2.resize(
            img,
            (max(1, int(round(w * scale))), max(1, int(round(h * scale)))),
            interpolation=cv2.INTER_AREA,
        )
    return img


def encode_compact_webp_b64(img: np.ndarray, max_edge: int = 320, quality: int = 58) -> str | None:
    """Downscale image to compact thumbnail size and encode as lossy WebP to minimize disk and RAM usage."""
    if img is None or img.size == 0:
        return None
    h, w = img.shape[:2]
    if max(h, w) > max_edge:
        scale = max_edge / float(max(h, w))
        target = (max(1, int(round(w * scale))), max(1, int(round(h * scale))))
        img = cv2.resize(img, target, interpolation=cv2.INTER_AREA)
    ok, buf = cv2.imencode(".webp", img, [cv2.IMWRITE_WEBP_QUALITY, quality])
    if not ok:
        return None
    return base64.b64encode(buf.tobytes()).decode("ascii")


def cosine_to_confidence(raw_cosine: float) -> float:
    """
    Map OpenCV SFace cosine similarity ([-1, 1]) to calibrated [0.0, 1.0] confidence.
    Anchor raw_cosine=0.45 (strict biometric verification cutoff) to 0.65 confidence.
    """
    strict_cutoff = 0.45
    if raw_cosine <= 0.0:
        return 0.0
    if raw_cosine < strict_cutoff:
        return (raw_cosine / strict_cutoff) * 0.65
    return min(1.0, 0.65 + ((raw_cosine - strict_cutoff) / (1.0 - strict_cutoff)) * 0.35)


class OpenCvOnnxFaceProvider(FaceVerificationProvider):
    """
    Self-hosted commercial-friendly biometric provider using:
      - OpenCV Zoo YuNet (Apache-2.0) for face detection + 5-point landmarks
      - OpenCV Zoo SFace (Apache-2.0) for 128-D face feature embeddings & cosine matching
      - Optional ONNX Anti-Spoofing (MiniFASNet) + multi-frame active motion/photometric liveness
    """

    def __init__(self, settings: Settings):
        self._settings = settings
        self._yunet_path = settings.model_path(settings.yunet_model_file)
        self._sface_path = settings.model_path(settings.sface_model_file)
        self._antispoof_path = settings.model_path(settings.antispoof_model_file)

        self._detector = None
        self._recognizer = None
        self._antispoof_session = None
        self._load_models()

    def _load_models(self) -> None:
        if self._yunet_path.exists():
            self._detector = cv2.FaceDetectorYN.create(
                str(self._yunet_path),
                "",
                (320, 320),
                score_threshold=0.45,
                nms_threshold=0.30,
                top_k=10,
            )
        if self._sface_path.exists():
            self._recognizer = cv2.FaceRecognizerSF.create(str(self._sface_path), "")
        if self._antispoof_path.exists():
            self._antispoof_session = ort.InferenceSession(
                str(self._antispoof_path),
                providers=["CPUExecutionProvider"],
            )

    @property
    def provider_name(self) -> str:
        return "OPENCV_ONNX_SFACE"

    @property
    def model_version(self) -> str:
        antispoof_tag = "+minifasnet" if self._antispoof_session is not None else "+multiframe-active"
        return f"yunet-2023mar/sface-2021dec{antispoof_tag}"

    def get_capabilities(self) -> dict:
        return {
            "provider": self.provider_name,
            "model_version": self.model_version,
            "detector_loaded": self._detector is not None,
            "recognizer_loaded": self._recognizer is not None,
            "anti_spoof_model_loaded": self._antispoof_session is not None,
            "supports_active_multiframe_liveness": True,
            "supports_passive_neural_antispoof": self._antispoof_session is not None,
            "yunet_path": str(self._yunet_path),
            "sface_path": str(self._sface_path),
            "antispoof_path": str(self._antispoof_path),
        }

    def _ensure_core_models(self) -> None:
        if self._detector is None or self._recognizer is None:
            raise ProviderConfigurationError(
                f"Required ONNX models missing. Run scripts/download_models.py to download "
                f"{self._yunet_path.name} and {self._sface_path.name} into {self._settings.models_dir}."
            )

    def create_liveness_session(self, challenge_type: str | None = None) -> LivenessSessionResponse:
        challenge = challenge_type or "HEAD_MOTION_OR_BLINK"
        instructions_map = {
            "HEAD_MOTION_OR_BLINK": "Look at the camera, blink naturally or turn your head slightly during 3-frame capture.",
            "BLINK": "Keep your face inside the oval and blink once while frames are captured.",
            "HEAD_TURN_LEFT": "Look straight, then slowly turn your head slightly left.",
            "HEAD_TURN_RIGHT": "Look straight, then slowly turn your head slightly right.",
        }
        return LivenessSessionResponse(
            session_id=str(uuid.uuid4()),
            provider=self.provider_name,
            challenge_type=challenge,
            instructions=instructions_map.get(challenge, instructions_map["HEAD_MOTION_OR_BLINK"]),
        )

    def _detect_faces(self, img: np.ndarray) -> np.ndarray:
        self._ensure_core_models()
        h, w = img.shape[:2]
        self._detector.setInputSize((w, h))
        _, faces = self._detector.detect(img)
        if faces is None:
            return np.empty((0, 15), dtype=np.float32)
        return faces

    def _evaluate_frame_quality(
        self,
        img: np.ndarray,
        min_detection_confidence: float | None = None,
    ) -> tuple[QualityMetrics, np.ndarray | None]:
        min_det = (
            min_detection_confidence
            if min_detection_confidence is not None
            else self._settings.min_face_detection_score
        )
        raw_faces = self._detect_faces(img)
        issues: list[str] = []

        if len(raw_faces) == 0:
            return (
                QualityMetrics(
                    face_count=0,
                    detection_confidence=0.0,
                    face_width_px=0,
                    face_height_px=0,
                    blur_variance=0.0,
                    brightness=0.0,
                    contrast=0.0,
                    frontal_symmetry_score=0.0,
                    passed=False,
                    issues=["NO_FACE_DETECTED"],
                ),
                None,
            )

        h_img, w_img = img.shape[:2]

        # Prioritize the prominent person directly in front of the camera (area + center proximity + confidence)
        def _foreground_rank(face_row: np.ndarray) -> float:
            fx, fy, fw, fh = [float(v) for v in face_row[:4]]
            conf = float(face_row[14])
            cx = (fx + fw * 0.5) / max(1.0, float(w_img))
            cy = (fy + fh * 0.5) / max(1.0, float(h_img))
            dist = math.hypot(cx - 0.5, cy - 0.5)
            center_weight = max(0.4, 1.0 - dist * 0.7)
            return conf * max(1.0, fw * fh) * center_weight

        best_face = max(raw_faces, key=_foreground_rank)
        x, y, bw, bh = [int(round(v)) for v in best_face[:4]]
        det_score = float(best_face[14])

        # Focus strictly on foreground faces (>= 55% of primary subject dimensions) so distant background passers-by
        # do not disrupt enrollment/verification while someone beside the subject still triggers MULTIPLE_FACES_DETECTED.
        secondary_min_score = max(0.75, min_det * 0.90)
        secondary_min_size = max(self._settings.min_face_size_px * 0.65, min(max(1, bw), max(1, bh)) * 0.55)
        plausible_faces = [
            f for f in raw_faces
            if float(f[14]) >= secondary_min_score
            and float(f[2]) >= secondary_min_size
            and float(f[3]) >= secondary_min_size
        ]
        face_count = 1 if (det_score < secondary_min_score or bw < secondary_min_size or bh < secondary_min_size) else len(plausible_faces)

        if face_count > 1:
            issues.append("MULTIPLE_FACES_DETECTED")

        x1 = max(0, x)
        y1 = max(0, y)
        x2 = min(w_img, x + max(1, bw))
        y2 = min(h_img, y + max(1, bh))
        roi = img[y1:y2, x1:x2]

        if det_score < min_det:
            issues.append("LOW_DETECTION_CONFIDENCE")
        if bw < self._settings.min_face_size_px or bh < self._settings.min_face_size_px:
            issues.append("FACE_TOO_SMALL")

        if roi.size == 0:
            issues.append("INVALID_FACE_CROP")
            return (
                QualityMetrics(
                    face_count=face_count,
                    detection_confidence=round(det_score, 4),
                    face_width_px=max(0, bw),
                    face_height_px=max(0, bh),
                    blur_variance=0.0,
                    brightness=0.0,
                    contrast=0.0,
                    frontal_symmetry_score=0.0,
                    passed=False,
                    issues=issues,
                ),
                None,
            )

        gray = cv2.cvtColor(roi, cv2.COLOR_BGR2GRAY)
        blur_var = float(cv2.Laplacian(gray, cv2.CV_64F).var())
        brightness = float(np.mean(gray))
        contrast = float(np.std(gray))

        if blur_var < self._settings.min_blur_variance:
            issues.append("IMAGE_TOO_BLURRY")
        if brightness < 35.0:
            issues.append("IMAGE_TOO_DARK")
        elif brightness > 228.0:
            issues.append("IMAGE_OVEREXPOSED")
        if contrast < 16.0:
            issues.append("LOW_CONTRAST")

        # 5-point landmarks symmetry: right_eye(4,5), left_eye(6,7), nose(8,9)
        rx, ry = float(best_face[4]), float(best_face[5])
        lx, ly = float(best_face[6]), float(best_face[7])
        nx = float(best_face[8])
        eye_dist = max(1.0, abs(lx - rx))
        d_right = abs(nx - rx)
        d_left = abs(lx - nx)
        yaw_ratio = min(d_right, d_left) / max(d_right, d_left, 1e-5)
        eye_tilt = abs(ly - ry) / eye_dist
        symmetry_score = max(0.0, min(1.0, yaw_ratio * (1.0 - min(0.5, eye_tilt))))

        if symmetry_score < 0.35:
            issues.append("EXTREME_HEAD_POSE")

        passed = len(issues) == 0
        return (
            QualityMetrics(
                face_count=face_count,
                detection_confidence=round(det_score, 4),
                face_width_px=bw,
                face_height_px=bh,
                blur_variance=round(blur_var, 2),
                brightness=round(brightness, 2),
                contrast=round(contrast, 2),
                frontal_symmetry_score=round(symmetry_score, 4),
                passed=passed,
                issues=issues,
                bbox_x=round(max(0.0, x1 / float(max(1, w_img))), 4),
                bbox_y=round(max(0.0, y1 / float(max(1, h_img))), 4),
                bbox_w=round(max(0.0, (x2 - x1) / float(max(1, w_img))), 4),
                bbox_h=round(max(0.0, (y2 - y1) / float(max(1, h_img))), 4),
            ),
            best_face,
        )

    def _run_antispoof_onnx(self, img: np.ndarray, face_row: np.ndarray) -> float | None:
        if self._antispoof_session is None:
            return None
        x, y, bw, bh = [float(v) for v in face_row[:4]]
        cx, cy = x + bw / 2.0, y + bh / 2.0
        scale = 2.7
        side = max(bw, bh) * scale
        x1 = max(0, int(cx - side / 2.0))
        y1 = max(0, int(cy - side / 2.0))
        x2 = min(img.shape[1], int(cx + side / 2.0))
        y2 = min(img.shape[0], int(cy + side / 2.0))
        crop = img[y1:y2, x1:x2]
        if crop.size == 0:
            return 0.0
        resized = cv2.resize(crop, (80, 80)).astype(np.float32)
        blob = np.transpose(resized, (2, 0, 1))[None, ...]
        input_name = self._antispoof_session.get_inputs()[0].name
        outputs = self._antispoof_session.run(None, {input_name: blob})
        logits = outputs[0][0]
        exp_logits = np.exp(logits - np.max(logits))
        probs = exp_logits / np.sum(exp_logits)
        # Class 1 in MiniFASNet is typically "real face"
        return float(probs[1]) if len(probs) > 1 else float(probs[0])

    def _evaluate_liveness(
        self,
        images: list[np.ndarray],
        faces: list[np.ndarray | None],
        require_liveness: bool,
    ) -> LivenessResult:
        issues: list[str] = []
        valid_pairs = [(img, f) for img, f in zip(images, faces) if f is not None]
        if not valid_pairs:
            return LivenessResult(
                passed=False,
                score=0.0,
                method="NONE",
                anti_spoof_model_loaded=self._antispoof_session is not None,
                frames_analyzed=len(images),
                issues=["NO_VALID_FACE_FOR_LIVENESS"],
            )

        # 1. Optional neural passive anti-spoofing ONNX
        passive_scores: list[float] = []
        if self._antispoof_session is not None:
            for img, face_row in valid_pairs:
                s = self._run_antispoof_onnx(img, face_row)
                if s is not None:
                    passive_scores.append(s)

        # 2. Photometric / screen moire sanity signals on primary face crop
        primary_img, primary_face = valid_pairs[0]
        px, py, pw, ph = [int(round(v)) for v in primary_face[:4]]
        h_img, w_img = primary_img.shape[:2]
        roi = primary_img[max(0, py):min(h_img, py + ph), max(0, px):min(w_img, px + pw)]
        ycrcb = cv2.cvtColor(roi, cv2.COLOR_BGR2YCrCb)
        cr_std = float(np.std(ycrcb[:, :, 1]))
        cb_std = float(np.std(ycrcb[:, :, 2]))
        if cr_std < 2.2 and cb_std < 2.2:
            issues.append("FLAT_CHROMATIC_SURFACE_SUSPECTED")

        # 3. Multi-frame active motion / replay protection
        if len(valid_pairs) >= 2:
            diffs = []
            landmark_shifts = []
            prev_gray = None
            prev_rel_lm = None
            # Fixed primary ROI ensures camera-space motion is measured without bbox cancellation
            fx1, fy1 = max(0, px), max(0, py)
            fx2, fy2 = min(w_img, px + max(1, pw)), min(h_img, py + max(1, ph))
            for img, f in valid_pairs:
                x, y, bw, bh = [float(v) for v in f[:4]]
                crop = img[fy1:min(img.shape[0], fy2), fx1:min(img.shape[1], fx2)]
                if crop.size == 0:
                    continue
                resized_gray = cv2.resize(cv2.cvtColor(crop, cv2.COLOR_BGR2GRAY), (96, 96))
                pts = np.array(f[4:14], dtype=np.float32).reshape(5, 2)
                rel_lm = ((pts - np.array([x, y], dtype=np.float32)) / np.array([max(bw, 1.0), max(bh, 1.0)], dtype=np.float32)).flatten()
                if prev_gray is not None and prev_rel_lm is not None:
                    mad = float(np.mean(np.abs(resized_gray.astype(np.float32) - prev_gray.astype(np.float32))))
                    lm_delta = float(np.linalg.norm(rel_lm - prev_rel_lm))
                    diffs.append(mad)
                    landmark_shifts.append(lm_delta)
                prev_gray = resized_gray
                prev_rel_lm = rel_lm

            max_mad = max(diffs) if diffs else 0.0
            max_lm = max(landmark_shifts) if landmark_shifts else 0.0

            # Identical / frozen frames indicate static photo or replay injection
            if max_mad < 0.75:
                issues.append("STATIC_FRAME_REPLAY_DETECTED")
            if max_lm < 0.004 and max_mad < 2.0:
                issues.append("NO_FACIAL_MICRO_MOTION")

            motion_score = min(1.0, (max_mad / 6.0) * 0.5 + (max_lm / 0.04) * 0.5)
            chrom_score = min(1.0, (cr_std + cb_std) / 14.0)
            if passive_scores:
                neural_score = float(np.mean(passive_scores))
                combined = 0.50 * neural_score + 0.35 * motion_score + 0.15 * chrom_score
                method = "ONNX_ANTISPOOF_PLUS_ACTIVE_MULTIFRAME"
            else:
                combined = 0.75 * motion_score + 0.25 * chrom_score
                method = "ACTIVE_MULTIFRAME_MOTION_AND_PHOTOMETRIC"

            if combined < self._settings.face_liveness_min_score:
                issues.append("LIVENESS_SCORE_BELOW_THRESHOLD")

            passed = len(issues) == 0
            return LivenessResult(
                passed=passed,
                score=round(float(combined), 4),
                method=method,
                anti_spoof_model_loaded=self._antispoof_session is not None,
                frames_analyzed=len(valid_pairs),
                issues=issues,
            )

        # Single frame submitted
        if passive_scores:
            neural_score = float(np.mean(passive_scores))
            if neural_score < self._settings.face_liveness_min_score:
                issues.append("PASSIVE_ANTISPOOF_FAILED")
            return LivenessResult(
                passed=len(issues) == 0,
                score=round(neural_score, 4),
                method="ONNX_PASSIVE_ANTISPOOF",
                anti_spoof_model_loaded=True,
                frames_analyzed=1,
                issues=issues,
            )

        # CRITICAL HONESTY GUARD: Never claim liveness verified on a single still frame without neural anti-spoof
        if require_liveness:
            issues.append("MULTI_FRAME_LIVENESS_REQUIRED")
        return LivenessResult(
            passed=False,
            score=0.0,
            method="SINGLE_FRAME_LIVENESS_UNSUPPORTED",
            anti_spoof_model_loaded=False,
            frames_analyzed=1,
            issues=issues,
        )

    def _extract_embedding(self, img: np.ndarray, face_row: np.ndarray) -> np.ndarray:
        self._ensure_core_models()
        aligned = self._recognizer.alignCrop(img, face_row)
        feature = self._recognizer.feature(aligned)
        vec = feature.flatten().astype(np.float32)
        norm = float(np.linalg.norm(vec))
        if norm > 0:
            vec = vec / norm
        return vec

    def check_quality(
        self,
        frames_b64: list[str],
        challenge_type: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> QualityCheckResponse:
        images = [decode_b64_image(f) for f in frames_b64]
        evals = [self._evaluate_frame_quality(img, min_detection_confidence) for img in images]
        primary_quality, _ = evals[0]
        faces = [f for _, f in evals]
        liveness = self._evaluate_liveness(images, faces, require_liveness=len(images) > 1)
        return QualityCheckResponse(
            provider=self.provider_name,
            quality=primary_quality,
            liveness=liveness,
        )

    def enroll(
        self,
        frames_b64: list[str],
        require_liveness: bool = True,
        challenge_type: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> EnrollResponse:
        self._ensure_core_models()
        min_det = (
            min_detection_confidence
            if min_detection_confidence is not None
            else self._settings.min_face_detection_score
        )
        images = [decode_b64_image(f) for f in frames_b64]
        evals = [self._evaluate_frame_quality(img, min_det) for img in images]
        passing = [(idx, q, f) for idx, (q, f) in enumerate(evals) if q.passed and f is not None]
        if passing:
            best_idx, primary_quality, primary_face = max(passing, key=lambda item: item[1].blur_variance)
        else:
            best_idx, (primary_quality, primary_face) = 0, evals[0]
        faces = [f for _, f in evals]

        if not primary_quality.passed or primary_face is None:
            return EnrollResponse(
                success=False,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=primary_quality,
                liveness=LivenessResult(
                    passed=False,
                    score=0.0,
                    method="SKIPPED_QUALITY_FAILED",
                    anti_spoof_model_loaded=self._antispoof_session is not None,
                    frames_analyzed=len(images),
                    issues=primary_quality.issues,
                ),
                failure_code=primary_quality.issues[0] if primary_quality.issues else "QUALITY_FAILED",
                message="Face image failed quality validation: " + ", ".join(primary_quality.issues),
            )

        liveness = self._evaluate_liveness(images, faces, require_liveness=require_liveness)
        if require_liveness and not liveness.passed:
            return EnrollResponse(
                success=False,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=primary_quality,
                liveness=liveness,
                failure_code=liveness.issues[0] if liveness.issues else "LIVENESS_FAILED",
                message="Liveness verification failed during enrollment: " + ", ".join(liveness.issues),
            )

        # Average normalized embeddings across valid quality-passing frames for higher template stability
        embeddings: list[np.ndarray] = []
        for img, (q, f) in zip(images, evals):
            if f is not None and q.face_count == 1 and q.detection_confidence >= min(0.75, min_det):
                embeddings.append(self._extract_embedding(img, f))
        if not embeddings:
            embeddings.append(self._extract_embedding(images[0], primary_face))

        mean_vec = np.mean(np.stack(embeddings, axis=0), axis=0).astype(np.float32)
        norm = float(np.linalg.norm(mean_vec))
        if norm > 0:
            mean_vec = mean_vec / norm

        template_b64 = base64.b64encode(mean_vec.tobytes()).decode("ascii")
        compact_b64 = encode_compact_webp_b64(images[best_idx])
        return EnrollResponse(
            success=True,
            provider=self.provider_name,
            model_version=self.model_version,
            template_b64=template_b64,
            embedding_dim=int(mean_vec.shape[0]),
            quality=primary_quality,
            liveness=liveness,
            message="Face template extracted successfully.",
            compressed_image_b64=compact_b64,
            compressed_format="webp" if compact_b64 else None,
        )

    def verify(
        self,
        probe_frames_b64: list[str],
        template_b64: str,
        threshold: float,
        require_liveness: bool = True,
        challenge_type: str | None = None,
        liveness_session_id: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> VerifyResponse:
        self._ensure_core_models()
        images = [decode_b64_image(f) for f in probe_frames_b64]
        evals = [self._evaluate_frame_quality(img, min_detection_confidence) for img in images]
        passing = [(idx, q, f) for idx, (q, f) in enumerate(evals) if q.passed and f is not None]
        if passing:
            best_idx, primary_quality, primary_face = max(passing, key=lambda item: item[1].blur_variance)
        else:
            best_idx, (primary_quality, primary_face) = 0, evals[0]
        faces = [f for _, f in evals]

        if not primary_quality.passed or primary_face is None:
            return VerifyResponse(
                decision=VerificationDecision.REJECTED,
                matched=False,
                confidence=0.0,
                raw_similarity=0.0,
                threshold_used=threshold,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=primary_quality,
                liveness=LivenessResult(
                    passed=False,
                    score=0.0,
                    method="SKIPPED_QUALITY_FAILED",
                    anti_spoof_model_loaded=self._antispoof_session is not None,
                    frames_analyzed=len(images),
                    issues=primary_quality.issues,
                ),
                failure_code=primary_quality.issues[0] if primary_quality.issues else "QUALITY_FAILED",
                message="Probe image failed quality check: " + ", ".join(primary_quality.issues),
            )

        liveness = self._evaluate_liveness(images, faces, require_liveness=require_liveness)
        if require_liveness and not liveness.passed:
            return VerifyResponse(
                decision=VerificationDecision.REJECTED,
                matched=False,
                confidence=0.0,
                raw_similarity=0.0,
                threshold_used=threshold,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=primary_quality,
                liveness=liveness,
                failure_code=liveness.issues[0] if liveness.issues else "LIVENESS_FAILED",
                message="Liveness verification failed: " + ", ".join(liveness.issues),
            )

        stored_raw = base64.b64decode(template_b64, validate=True)
        stored_vec = np.frombuffer(stored_raw, dtype=np.float32).copy()
        if stored_vec.shape[0] != 128 or math.isnan(float(np.linalg.norm(stored_vec))):
            raise ValueError("Invalid stored SFace template dimension")

        probe_vec = self._extract_embedding(images[best_idx], primary_face)
        raw_cos = float(
            self._recognizer.match(
                probe_vec.reshape(1, -1),
                stored_vec.reshape(1, -1),
                cv2.FaceRecognizerSF_FR_COSINE,
            )
        )
        confidence = round(cosine_to_confidence(raw_cos), 4)
        compact_b64 = encode_compact_webp_b64(images[best_idx])

        if confidence >= threshold:
            return VerifyResponse(
                decision=VerificationDecision.VERIFIED,
                matched=True,
                confidence=confidence,
                raw_similarity=round(raw_cos, 4),
                threshold_used=threshold,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=primary_quality,
                liveness=liveness,
                message="Face verified successfully.",
                compressed_image_b64=compact_b64,
                compressed_format="webp" if compact_b64 else None,
            )

        # Borderline gray zone for manual review vs hard mismatch rejection
        gray_zone_floor = max(0.0, threshold - 0.05)
        if confidence >= gray_zone_floor:
            return VerifyResponse(
                decision=VerificationDecision.MANUAL_REVIEW,
                matched=False,
                confidence=confidence,
                raw_similarity=round(raw_cos, 4),
                threshold_used=threshold,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=primary_quality,
                liveness=liveness,
                failure_code="BORDERLINE_CONFIDENCE",
                message="Face match confidence is borderline; manual attendance review recommended.",
                compressed_image_b64=compact_b64,
                compressed_format="webp" if compact_b64 else None,
            )

        return VerifyResponse(
            decision=VerificationDecision.REJECTED,
            matched=False,
            confidence=confidence,
            raw_similarity=round(raw_cos, 4),
            threshold_used=threshold,
            provider=self.provider_name,
            model_version=self.model_version,
            quality=primary_quality,
            liveness=liveness,
            failure_code="FACE_MISMATCH",
            message="Face does not match enrolled biometric template.",
        )
