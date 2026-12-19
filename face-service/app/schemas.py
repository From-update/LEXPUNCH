from enum import Enum
from pydantic import BaseModel, Field


class VerificationDecision(str, Enum):
    VERIFIED = "VERIFIED"
    REJECTED = "REJECTED"
    MANUAL_REVIEW = "MANUAL_REVIEW"


class QualityMetrics(BaseModel):
    face_count: int
    detection_confidence: float
    face_width_px: int
    face_height_px: int
    blur_variance: float
    brightness: float
    contrast: float
    frontal_symmetry_score: float
    passed: bool
    issues: list[str] = Field(default_factory=list)
    bbox_x: float | None = None
    bbox_y: float | None = None
    bbox_w: float | None = None
    bbox_h: float | None = None


class LivenessResult(BaseModel):
    passed: bool
    score: float
    method: str
    anti_spoof_model_loaded: bool
    frames_analyzed: int
    issues: list[str] = Field(default_factory=list)


class LivenessSessionRequest(BaseModel):
    challenge_type: str | None = "HEAD_MOTION_OR_BLINK"


class LivenessSessionResponse(BaseModel):
    session_id: str
    provider: str
    challenge_type: str
    instructions: str


class QualityCheckRequest(BaseModel):
    frames_b64: list[str] = Field(..., min_length=1, max_length=10)
    challenge_type: str | None = None
    min_detection_confidence: float | None = Field(default=None, ge=0.45, le=0.99)


class QualityCheckResponse(BaseModel):
    provider: str
    quality: QualityMetrics
    liveness: LivenessResult


class EnrollRequest(BaseModel):
    frames_b64: list[str] = Field(..., min_length=1, max_length=10)
    challenge_type: str | None = "HEAD_MOTION_OR_BLINK"
    require_liveness: bool = True
    min_detection_confidence: float | None = Field(default=None, ge=0.45, le=0.99)


class EnrollResponse(BaseModel):
    success: bool
    provider: str
    model_version: str
    template_b64: str | None = None
    embedding_dim: int = 0
    quality: QualityMetrics
    liveness: LivenessResult
    failure_code: str | None = None
    message: str
    compressed_image_b64: str | None = None
    compressed_format: str | None = None


class VerifyRequest(BaseModel):
    probe_frames_b64: list[str] = Field(..., min_length=1, max_length=10)
    template_b64: str
    threshold: float = Field(default=0.65, ge=0.1, le=0.99)
    require_liveness: bool = True
    challenge_type: str | None = "HEAD_MOTION_OR_BLINK"
    liveness_session_id: str | None = None
    min_detection_confidence: float | None = Field(default=None, ge=0.45, le=0.99)


class VerifyResponse(BaseModel):
    decision: VerificationDecision
    matched: bool
    confidence: float
    raw_similarity: float
    threshold_used: float
    provider: str
    model_version: str
    quality: QualityMetrics
    liveness: LivenessResult
    failure_code: str | None = None
    message: str
    compressed_image_b64: str | None = None
    compressed_format: str | None = None
