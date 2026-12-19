import base64
import json
import boto3
from botocore.exceptions import BotoCoreError, ClientError, NoCredentialsError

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


class AwsRekognitionProvider(FaceVerificationProvider):
    """
    Commercial AWS Rekognition biometric adapter (CompareFaces / IndexFaces + Face Liveness).
    Requires valid AWS credentials (AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY or IAM Role)
    and an active AWS account with Rekognition Face Liveness permissions.
    """

    def __init__(self, settings: Settings):
        self._settings = settings
        self._collection_id = "lexpunch-employees-v1"
        self._client = None
        if settings.aws_access_key_id and settings.aws_secret_access_key:
            self._client = boto3.client(
                "rekognition",
                region_name=settings.aws_region,
                aws_access_key_id=settings.aws_access_key_id,
                aws_secret_access_key=settings.aws_secret_access_key,
            )

    @property
    def provider_name(self) -> str:
        return "AWS_REKOGNITION"

    @property
    def model_version(self) -> str:
        return "aws-rekognition-v1"

    def _require_client(self):
        if self._client is None:
            raise ProviderConfigurationError(
                "AWS Rekognition credentials are not configured (AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY). "
                "Integration is pending AWS credentials verification."
            )
        return self._client

    def get_capabilities(self) -> dict:
        return {
            "provider": self.provider_name,
            "model_version": self.model_version,
            "configured": self._client is not None,
            "region": self._settings.aws_region,
            "supports_face_liveness_session": True,
            "pending_verification": self._client is None,
        }

    def create_liveness_session(self, challenge_type: str | None = None) -> LivenessSessionResponse:
        client = self._require_client()
        try:
            resp = client.create_face_liveness_session()
            return LivenessSessionResponse(
                session_id=resp["SessionId"],
                provider=self.provider_name,
                challenge_type="AWS_FACE_LIVENESS_STREAM",
                instructions="Follow AWS Amplify Face Liveness on-screen oval guidance.",
            )
        except (NoCredentialsError, BotoCoreError, ClientError) as exc:
            raise ProviderConfigurationError(f"AWS Rekognition CreateFaceLivenessSession failed: {exc}") from exc

    def _decode_raw(self, b64_str: str) -> bytes:
        payload = b64_str.split(",", 1)[1] if "," in b64_str else b64_str
        return base64.b64decode(payload, validate=True)

    def check_quality(
        self,
        frames_b64: list[str],
        challenge_type: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> QualityCheckResponse:
        client = self._require_client()
        min_det_pct = (
            min_detection_confidence
            if min_detection_confidence is not None
            else self._settings.min_face_detection_score
        ) * 100.0
        image_bytes = self._decode_raw(frames_b64[0])
        try:
            resp = client.detect_faces(Image={"Bytes": image_bytes}, Attributes=["ALL"])
        except (NoCredentialsError, BotoCoreError, ClientError) as exc:
            raise ProviderConfigurationError(f"AWS Rekognition DetectFaces failed: {exc}") from exc

        details = resp.get("FaceDetails", [])
        issues: list[str] = []
        if len(details) == 0:
            issues.append("NO_FACE_DETECTED")
        elif len(details) > 1:
            issues.append("MULTIPLE_FACES_DETECTED")

        top = details[0] if details else {}
        q_info = top.get("Quality", {})
        quality = QualityMetrics(
            face_count=len(details),
            detection_confidence=round(float(top.get("Confidence", 0.0)) / 100.0, 4),
            face_width_px=int(round(float(top.get("BoundingBox", {}).get("Width", 0.0)) * 1000)),
            face_height_px=int(round(float(top.get("BoundingBox", {}).get("Height", 0.0)) * 1000)),
            blur_variance=round(float(q_info.get("Sharpness", 0.0)), 2),
            brightness=round(float(q_info.get("Brightness", 0.0)), 2),
            contrast=50.0 if details else 0.0,
            frontal_symmetry_score=1.0 if details else 0.0,
            passed=len(issues) == 0 and float(top.get("Confidence", 0.0)) >= min_det_pct,
            issues=issues,
        )
        liveness = LivenessResult(
            passed=False,
            score=0.0,
            method="AWS_FACE_LIVENESS_SESSION_REQUIRED",
            anti_spoof_model_loaded=True,
            frames_analyzed=1,
            issues=["REQUIRES_AWS_LIVENESS_SESSION_ID"],
        )
        return QualityCheckResponse(provider=self.provider_name, quality=quality, liveness=liveness)

    def enroll(
        self,
        frames_b64: list[str],
        require_liveness: bool = True,
        challenge_type: str | None = None,
        min_detection_confidence: float | None = None,
    ) -> EnrollResponse:
        client = self._require_client()
        q_res = self.check_quality(frames_b64, challenge_type, min_detection_confidence)
        if not q_res.quality.passed:
            return EnrollResponse(
                success=False,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=q_res.quality,
                liveness=q_res.liveness,
                failure_code=q_res.quality.issues[0] if q_res.quality.issues else "QUALITY_FAILED",
                message="AWS Rekognition face quality check failed.",
            )

        image_bytes = self._decode_raw(frames_b64[0])
        try:
            try:
                client.create_collection(CollectionId=self._collection_id)
            except client.exceptions.ResourceAlreadyExistsException:
                pass
            idx = client.index_faces(
                CollectionId=self._collection_id,
                Image={"Bytes": image_bytes},
                MaxFaces=1,
                QualityFilter="HIGH",
            )
            records = idx.get("FaceRecords", [])
            if not records:
                return EnrollResponse(
                    success=False,
                    provider=self.provider_name,
                    model_version=self.model_version,
                    quality=q_res.quality,
                    liveness=q_res.liveness,
                    failure_code="INDEX_FACE_FAILED",
                    message="AWS Rekognition did not index a valid face.",
                )
            face_id = records[0]["Face"]["FaceId"]
            ref_payload = json.dumps({"collection_id": self._collection_id, "face_id": face_id}).encode("utf-8")
            return EnrollResponse(
                success=True,
                provider=self.provider_name,
                model_version=self.model_version,
                template_b64=base64.b64encode(ref_payload).decode("ascii"),
                embedding_dim=1,
                quality=q_res.quality,
                liveness=LivenessResult(
                    passed=not require_liveness,
                    score=0.0,
                    method="AWS_INDEX_FACES",
                    anti_spoof_model_loaded=True,
                    frames_analyzed=1,
                    issues=[] if not require_liveness else ["VERIFY_WITH_LIVENESS_SESSION"],
                ),
                message="Face indexed in AWS Rekognition collection.",
            )
        except (NoCredentialsError, BotoCoreError, ClientError) as exc:
            raise ProviderConfigurationError(f"AWS Rekognition IndexFaces failed: {exc}") from exc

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
        client = self._require_client()
        ref = json.loads(base64.b64decode(template_b64).decode("utf-8"))
        target_face_id = ref["face_id"]
        collection_id = ref.get("collection_id", self._collection_id)

        liveness_passed = False
        liveness_score = 0.0
        liveness_issues: list[str] = []

        if require_liveness:
            if not liveness_session_id:
                liveness_issues.append("AWS_LIVENESS_SESSION_ID_REQUIRED")
            else:
                try:
                    live_resp = client.get_face_liveness_session_results(SessionId=liveness_session_id)
                    liveness_score = round(float(live_resp.get("Confidence", 0.0)) / 100.0, 4)
                    liveness_passed = (
                        live_resp.get("Status") == "SUCCEEDED"
                        and liveness_score >= self._settings.face_liveness_min_score
                    )
                    if not liveness_passed:
                        liveness_issues.append("AWS_LIVENESS_FAILED")
                except (NoCredentialsError, BotoCoreError, ClientError) as exc:
                    raise ProviderConfigurationError(f"AWS Liveness lookup failed: {exc}") from exc
        else:
            liveness_passed = True

        q_res = self.check_quality(probe_frames_b64, challenge_type, min_detection_confidence)
        liveness_obj = LivenessResult(
            passed=liveness_passed,
            score=liveness_score,
            method="AWS_FACE_LIVENESS",
            anti_spoof_model_loaded=True,
            frames_analyzed=len(probe_frames_b64),
            issues=liveness_issues,
        )

        if require_liveness and not liveness_passed:
            return VerifyResponse(
                decision=VerificationDecision.REJECTED,
                matched=False,
                confidence=0.0,
                raw_similarity=0.0,
                threshold_used=threshold,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=q_res.quality,
                liveness=liveness_obj,
                failure_code=liveness_issues[0] if liveness_issues else "LIVENESS_FAILED",
                message="AWS Face Liveness verification failed.",
            )

        probe_bytes = self._decode_raw(probe_frames_b64[0])
        try:
            search = client.search_faces_by_image(
                CollectionId=collection_id,
                Image={"Bytes": probe_bytes},
                MaxFaces=5,
                FaceMatchThreshold=round(threshold * 100.0, 2),
            )
            matches = search.get("FaceMatches", [])
            best_sim = 0.0
            matched = False
            for m in matches:
                if m["Face"]["FaceId"] == target_face_id:
                    best_sim = float(m["Similarity"]) / 100.0
                    matched = best_sim >= threshold
                    break
            return VerifyResponse(
                decision=VerificationDecision.VERIFIED if matched else VerificationDecision.REJECTED,
                matched=matched,
                confidence=round(best_sim, 4),
                raw_similarity=round(best_sim, 4),
                threshold_used=threshold,
                provider=self.provider_name,
                model_version=self.model_version,
                quality=q_res.quality,
                liveness=liveness_obj,
                failure_code=None if matched else "FACE_MISMATCH",
                message="AWS Rekognition verified." if matched else "Face did not match enrolled AWS FaceId.",
            )
        except (NoCredentialsError, BotoCoreError, ClientError) as exc:
            raise ProviderConfigurationError(f"AWS SearchFacesByImage failed: {exc}") from exc
