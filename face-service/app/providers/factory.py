from functools import lru_cache
from app.config import get_settings
from app.providers.aws_rekognition import AwsRekognitionProvider
from app.providers.base import FaceVerificationProvider
from app.providers.opencv_onnx import OpenCvOnnxFaceProvider


@lru_cache
def get_face_provider() -> FaceVerificationProvider:
    settings = get_settings()
    provider_key = settings.face_provider.strip().lower()
    if provider_key == "aws_rekognition":
        return AwsRekognitionProvider(settings)
    return OpenCvOnnxFaceProvider(settings)
