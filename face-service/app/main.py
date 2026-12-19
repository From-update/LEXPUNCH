from fastapi import Depends, FastAPI, Header, HTTPException, status
from app.config import Settings, get_settings
from app.providers.base import FaceVerificationProvider, ProviderConfigurationError
from app.providers.factory import get_face_provider
from app.schemas import (
    EnrollRequest,
    EnrollResponse,
    LivenessSessionRequest,
    LivenessSessionResponse,
    QualityCheckRequest,
    QualityCheckResponse,
    VerifyRequest,
    VerifyResponse,
)

app = FastAPI(
    title="LexPunch Face Verification Service",
    description="Provider-independent biometric face enrollment, matching, quality, and liveness microservice.",
    version="1.0.0",
)


def verify_service_token(
    x_service_token: str | None = Header(default=None, alias="X-Service-Token"),
    settings: Settings = Depends(get_settings),
) -> None:
    if not x_service_token or x_service_token != settings.service_token:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Unauthorized internal biometric service access.",
        )


@app.get("/health")
def health(provider: FaceVerificationProvider = Depends(get_face_provider)) -> dict:
    return {
        "status": "UP",
        "service": "lexpunch-face-service",
        "capabilities": provider.get_capabilities(),
    }


@app.post(
    "/api/v1/face/liveness/session",
    response_model=LivenessSessionResponse,
    dependencies=[Depends(verify_service_token)],
)
def create_liveness_session(
    request: LivenessSessionRequest,
    provider: FaceVerificationProvider = Depends(get_face_provider),
) -> LivenessSessionResponse:
    try:
        return provider.create_liveness_session(request.challenge_type)
    except ProviderConfigurationError as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from exc


@app.post(
    "/api/v1/face/quality",
    response_model=QualityCheckResponse,
    dependencies=[Depends(verify_service_token)],
)
def check_quality(
    request: QualityCheckRequest,
    provider: FaceVerificationProvider = Depends(get_face_provider),
) -> QualityCheckResponse:
    try:
        return provider.check_quality(
            request.frames_b64,
            request.challenge_type,
            request.min_detection_confidence,
        )
    except ProviderConfigurationError as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from exc
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc


@app.post(
    "/api/v1/face/enroll",
    response_model=EnrollResponse,
    dependencies=[Depends(verify_service_token)],
)
def enroll_face(
    request: EnrollRequest,
    provider: FaceVerificationProvider = Depends(get_face_provider),
) -> EnrollResponse:
    try:
        return provider.enroll(
            frames_b64=request.frames_b64,
            require_liveness=request.require_liveness,
            challenge_type=request.challenge_type,
            min_detection_confidence=request.min_detection_confidence,
        )
    except ProviderConfigurationError as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from exc
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc


@app.post(
    "/api/v1/face/verify",
    response_model=VerifyResponse,
    dependencies=[Depends(verify_service_token)],
)
def verify_face(
    request: VerifyRequest,
    provider: FaceVerificationProvider = Depends(get_face_provider),
) -> VerifyResponse:
    try:
        return provider.verify(
            probe_frames_b64=request.probe_frames_b64,
            template_b64=request.template_b64,
            threshold=request.threshold,
            require_liveness=request.require_liveness,
            challenge_type=request.challenge_type,
            liveness_session_id=request.liveness_session_id,
            min_detection_confidence=request.min_detection_confidence,
        )
    except ProviderConfigurationError as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from exc
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc
