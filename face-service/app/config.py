from functools import lru_cache
from pathlib import Path
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    app_name: str = "LexPunch Face Verification Service"
    app_env: str = "dev"
    service_token: str = "change_me_internal_face_service_token"

    face_provider: str = "opencv_onnx"
    models_dir: str = "./models"
    yunet_model_file: str = "face_detection_yunet_2023mar.onnx"
    sface_model_file: str = "face_recognition_sface_2021dec.onnx"
    antispoof_model_file: str = "minifasnet_v2.onnx"

    face_match_threshold: float = 0.65
    face_liveness_min_score: float = 0.60
    min_face_detection_score: float = 0.85
    min_face_size_px: int = 80
    min_blur_variance: float = 22.0
    require_antispoof_model: bool = False

    aws_region: str = "ap-south-1"
    aws_access_key_id: str | None = None
    aws_secret_access_key: str | None = None

    def model_path(self, filename: str) -> Path:
        return Path(self.models_dir).resolve() / filename


@lru_cache
def get_settings() -> Settings:
    return Settings()
