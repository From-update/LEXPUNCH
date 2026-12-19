import base64
import cv2
import numpy as np
from fastapi.testclient import TestClient

from app.config import get_settings
from app.main import app
from app.providers.aws_rekognition import AwsRekognitionProvider
from app.providers.base import ProviderConfigurationError
from app.providers.opencv_onnx import OpenCvOnnxFaceProvider, cosine_to_confidence

client = TestClient(app)
HEADERS = {"X-Service-Token": get_settings().service_token}


def encode_img_b64(img: np.ndarray) -> str:
    ok, buf = cv2.imencode(".jpg", img)
    assert ok
    return base64.b64encode(buf.tobytes()).decode("ascii")


def test_health_endpoint():
    res = client.get("/health")
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "UP"
    assert body["capabilities"]["provider"] == "OPENCV_ONNX_SFACE"
    assert body["capabilities"]["detector_loaded"] is True
    assert body["capabilities"]["recognizer_loaded"] is True


def test_service_token_required():
    res = client.post("/api/v1/face/liveness/session", json={"challenge_type": "BLINK"})
    assert res.status_code == 401

    ok_res = client.post("/api/v1/face/liveness/session", json={"challenge_type": "BLINK"}, headers=HEADERS)
    assert ok_res.status_code == 200
    assert ok_res.json()["session_id"]


def test_no_face_detected_returns_failed_quality():
    blank = np.full((320, 320, 3), 128, dtype=np.uint8)
    b64 = encode_img_b64(blank)
    res = client.post(
        "/api/v1/face/enroll",
        json={"frames_b64": [b64], "require_liveness": True},
        headers=HEADERS,
    )
    assert res.status_code == 200
    data = res.json()
    assert data["success"] is False
    assert data["failure_code"] == "NO_FACE_DETECTED"
    assert data["quality"]["face_count"] == 0


def test_cosine_confidence_calibration():
    assert cosine_to_confidence(0.45) == 0.65
    assert cosine_to_confidence(0.8) > 0.85
    assert cosine_to_confidence(0.2) < 0.35


def test_aws_provider_requires_credentials():
    settings = get_settings().model_copy(update={"aws_access_key_id": None, "aws_secret_access_key": None})
    aws = AwsRekognitionProvider(settings)
    assert aws.get_capabilities()["pending_verification"] is True
    try:
        aws.create_liveness_session()
        assert False, "Expected ProviderConfigurationError"
    except ProviderConfigurationError as exc:
        assert "not configured" in str(exc).lower()


def test_single_frame_never_falsely_claims_liveness():
    provider = OpenCvOnnxFaceProvider(get_settings())
    # Create textured dummy frame & fake face row to exercise honesty guard
    img = np.random.randint(60, 200, (320, 320, 3), dtype=np.uint8)
    fake_face = np.array([60, 60, 140, 140, 100, 110, 160, 110, 130, 140, 105, 170, 155, 170, 0.95], dtype=np.float32)
    liveness = provider._evaluate_liveness([img], [fake_face], require_liveness=True)
    if not liveness.anti_spoof_model_loaded:
        assert liveness.passed is False
        assert "MULTI_FRAME_LIVENESS_REQUIRED" in liveness.issues


def test_static_replay_frames_rejected():
    provider = OpenCvOnnxFaceProvider(get_settings())
    img = np.random.randint(50, 210, (320, 320, 3), dtype=np.uint8)
    face = np.array([60, 60, 160, 160, 100, 110, 170, 110, 135, 145, 105, 180, 165, 180, 0.96], dtype=np.float32)
    liveness = provider._evaluate_liveness([img, img.copy(), img.copy()], [face, face, face], require_liveness=True)
    assert liveness.passed is False
    assert "STATIC_FRAME_REPLAY_DETECTED" in liveness.issues


def test_multiframe_micro_motion_liveness_passes():
    provider = OpenCvOnnxFaceProvider(get_settings())
    rng = np.random.default_rng(42)
    base = rng.integers(40, 220, (320, 320, 3), dtype=np.uint8)
    # Simulate natural head/eye shift and slight lighting delta across frames
    f1 = base.copy()
    f2 = np.roll(base, shift=4, axis=1)
    f3 = np.roll(base, shift=-3, axis=0)
    face1 = np.array([60, 60, 160, 160, 100, 110, 170, 110, 135, 145, 105, 180, 165, 180, 0.96], dtype=np.float32)
    face2 = np.array([64, 60, 160, 160, 104, 110, 174, 110, 141, 145, 109, 180, 169, 180, 0.96], dtype=np.float32)
    face3 = np.array([60, 57, 160, 160, 100, 107, 170, 107, 135, 142, 105, 177, 165, 177, 0.96], dtype=np.float32)
    liveness = provider._evaluate_liveness([f1, f2, f3], [face1, face2, face3], require_liveness=True)
    assert liveness.passed is True
    assert liveness.score >= 0.60


def _make_live_burst(img_path: str) -> list[str]:
    from pathlib import Path

    img = cv2.imread(str(Path(__file__).parent / "fixtures" / img_path))
    assert img is not None
    img = cv2.resize(img, (480, 480))
    h, w = img.shape[:2]
    m2 = cv2.getRotationMatrix2D((w / 2, h / 2), 3.0, 1.02)
    f2 = cv2.warpAffine(img, m2, (w, h), borderMode=cv2.BORDER_REFLECT)
    m3 = cv2.getRotationMatrix2D((w / 2, h / 2), -2.5, 0.99)
    f3 = cv2.warpAffine(img, m3, (w, h), borderMode=cv2.BORDER_REFLECT)
    return [encode_img_b64(img), encode_img_b64(f2), encode_img_b64(f3)]


def test_real_yunet_sface_enroll_verify_and_mismatch():
    burst_a = _make_live_burst("char_a.jpg")
    burst_b = _make_live_burst("char_b.jpg")

    enroll_res = client.post(
        "/api/v1/face/enroll",
        json={"frames_b64": burst_a, "require_liveness": True},
        headers=HEADERS,
    )
    assert enroll_res.status_code == 200
    enroll_data = enroll_res.json()
    assert enroll_data["success"] is True, enroll_data
    assert enroll_data["embedding_dim"] == 128
    assert enroll_data["quality"]["face_count"] == 1
    assert enroll_data["liveness"]["passed"] is True
    assert enroll_data["compressed_format"] == "webp"
    webp_bytes = base64.b64decode(enroll_data["compressed_image_b64"])
    assert webp_bytes[:4] == b"RIFF" and webp_bytes[8:12] == b"WEBP"
    assert len(webp_bytes) < 25_000
    template_b64 = enroll_data["template_b64"]

    # Same character (different frame order / angles) should VERIFY
    verify_same = client.post(
        "/api/v1/face/verify",
        json={
            "probe_frames_b64": [burst_a[1], burst_a[2], burst_a[0]],
            "template_b64": template_b64,
            "threshold": 0.65,
            "require_liveness": True,
        },
        headers=HEADERS,
    )
    assert verify_same.status_code == 200
    same_data = verify_same.json()
    assert same_data["decision"] == "VERIFIED", same_data
    assert same_data["matched"] is True
    assert same_data["confidence"] >= 0.65

    # Different character should REJECT
    verify_diff = client.post(
        "/api/v1/face/verify",
        json={
            "probe_frames_b64": burst_b,
            "template_b64": template_b64,
            "threshold": 0.65,
            "require_liveness": True,
        },
        headers=HEADERS,
    )
    assert verify_diff.status_code == 200
    diff_data = verify_diff.json()
    assert diff_data["matched"] is False
    assert diff_data["decision"] == "REJECTED"
    assert diff_data["failure_code"] == "FACE_MISMATCH"


def test_single_photo_admin_enroll_and_custom_detection_confidence():
    burst_a = _make_live_burst("char_a.jpg")
    # Single still photo with require_liveness=False succeeds when quality & detection pass
    admin_enroll = client.post(
        "/api/v1/face/enroll",
        json={
            "frames_b64": [burst_a[0]],
            "require_liveness": False,
            "min_detection_confidence": 0.60,
        },
        headers=HEADERS,
    )
    assert admin_enroll.status_code == 200
    ok_data = admin_enroll.json()
    assert ok_data["success"] is True
    assert ok_data["liveness"]["passed"] is False

    # Unreachably high detection confidence rejects with LOW_DETECTION_CONFIDENCE
    strict_enroll = client.post(
        "/api/v1/face/enroll",
        json={
            "frames_b64": [burst_a[0]],
            "require_liveness": False,
            "min_detection_confidence": 0.99,
        },
        headers=HEADERS,
    )
    assert strict_enroll.status_code == 200
    strict_data = strict_enroll.json()
    if strict_data["quality"]["detection_confidence"] < 0.99:
        assert strict_data["success"] is False
        assert "LOW_DETECTION_CONFIDENCE" in strict_data["quality"]["issues"]


def test_high_resolution_phone_selfie_and_true_multiface_detection():
    from pathlib import Path

    img = cv2.imread(str(Path(__file__).parent / "fixtures" / "char_a.jpg"))
    assert img is not None
    # High-res 2400px phone camera frame should be downscaled cleanly and pass without blur/scale artifacts
    hi_res = cv2.resize(img, (2400, 2400), interpolation=cv2.INTER_CUBIC)
    hi_b64 = encode_img_b64(hi_res)
    q_res = client.post(
        "/api/v1/face/quality",
        json={"frames_b64": [hi_b64]},
        headers=HEADERS,
    )
    assert q_res.status_code == 200
    q_data = q_res.json()["quality"]
    assert q_data["passed"] is True, q_data
    assert q_data["face_count"] == 1

    # Side-by-side two real faces MUST still reject as MULTIPLE_FACES_DETECTED
    img_b = cv2.imread(str(Path(__file__).parent / "fixtures" / "char_b.jpg"))
    assert img_b is not None
    left = cv2.resize(img, (320, 320))
    right = cv2.resize(img_b, (320, 320))
    duo = np.hstack([left, right])
    duo_res = client.post(
        "/api/v1/face/quality",
        json={"frames_b64": [encode_img_b64(duo)]},
        headers=HEADERS,
    )
    assert duo_res.status_code == 200
    duo_q = duo_res.json()["quality"]
    assert duo_q["face_count"] == 2
    assert "MULTIPLE_FACES_DETECTED" in duo_q["issues"]

