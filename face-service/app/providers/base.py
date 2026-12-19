from abc import ABC, abstractmethod
from app.schemas import (
    EnrollResponse,
    LivenessSessionResponse,
    QualityCheckResponse,
    VerifyResponse,
)


class ProviderConfigurationError(RuntimeError):
    """Raised when a face verification provider is missing required models or credentials."""


class FaceVerificationProvider(ABC):
    """Provider-independent biometric verification and liveness interface."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Unique canonical provider identifier."""

    @property
    @abstractmethod
    def model_version(self) -> str:
        """Model or SDK version identifier stored with enrolled templates."""

    @abstractmethod
    def get_capabilities(self) -> dict:
        """Return runtime availability, loaded models, and supported liveness capabilities."""

    @abstractmethod
    def create_liveness_session(self, challenge_type: str | None = None) -> LivenessSessionResponse:
        """Create a liveness challenge or vendor session."""

    @abstractmethod
    def check_quality(
        self,
        frames_b64: list[str],
        challenge_type: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> QualityCheckResponse:
        """Validate image quality and liveness across captured frames."""

    @abstractmethod
    def enroll(
        self,
        frames_b64: list[str],
        require_liveness: bool = True,
        challenge_type: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> EnrollResponse:
        """Validate frames and extract a non-reversible biometric template."""

    @abstractmethod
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
        """Verify probe frames against a stored biometric template."""
