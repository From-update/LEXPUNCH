package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.ApiException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.dto.BiometricDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class FaceServiceClient {

    private final RestClient restClient;
    private final String serviceToken;

    public FaceServiceClient(AppProperties properties) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        int timeoutMs = (int) Duration.ofSeconds(properties.faceService().timeoutSeconds()).toMillis();
        rf.setConnectTimeout(timeoutMs);
        rf.setReadTimeout(timeoutMs);

        this.restClient = RestClient.builder()
            .baseUrl(properties.faceService().baseUrl())
            .requestFactory(rf)
            .build();
        this.serviceToken = properties.faceService().serviceToken();
    }

    public FaceServiceEnrollResponse enroll(List<String> framesB64, boolean requireLiveness, String challengeType) {
        return enroll(framesB64, requireLiveness, challengeType, null);
    }

    public FaceServiceEnrollResponse enroll(
        List<String> framesB64,
        boolean requireLiveness,
        String challengeType,
        Double minDetectionConfidence
    ) {
        try {
            var payload = new java.util.HashMap<String, Object>();
            payload.put("frames_b64", framesB64);
            payload.put("require_liveness", requireLiveness);
            payload.put("challenge_type", challengeType != null ? challengeType : "HEAD_MOTION_OR_BLINK");
            if (minDetectionConfidence != null) {
                payload.put("min_detection_confidence", minDetectionConfidence);
            }
            FaceServiceEnrollResponse resp = restClient.post()
                .uri("/api/v1/face/enroll")
                .header("X-Service-Token", serviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(FaceServiceEnrollResponse.class);
            if (resp == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "FACE_SERVICE_EMPTY", "Empty response from face verification service.");
            }
            return resp;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "Biometric verification service is currently unavailable: " + ex.getMessage());
        }
    }

    public FaceServiceVerifyResponse verify(
        List<String> probeFramesB64,
        String templateB64,
        double threshold,
        boolean requireLiveness,
        String challengeType,
        String livenessSessionId
    ) {
        return verify(probeFramesB64, templateB64, threshold, requireLiveness, challengeType, livenessSessionId, null);
    }

    public FaceServiceVerifyResponse verify(
        List<String> probeFramesB64,
        String templateB64,
        double threshold,
        boolean requireLiveness,
        String challengeType,
        String livenessSessionId,
        Double minDetectionConfidence
    ) {
        try {
            var payload = new java.util.HashMap<String, Object>();
            payload.put("probe_frames_b64", probeFramesB64);
            payload.put("template_b64", templateB64);
            payload.put("threshold", threshold);
            payload.put("require_liveness", requireLiveness);
            if (challengeType != null) payload.put("challenge_type", challengeType);
            if (livenessSessionId != null) payload.put("liveness_session_id", livenessSessionId);
            if (minDetectionConfidence != null) payload.put("min_detection_confidence", minDetectionConfidence);

            FaceServiceVerifyResponse resp = restClient.post()
                .uri("/api/v1/face/verify")
                .header("X-Service-Token", serviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(FaceServiceVerifyResponse.class);
            if (resp == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "FACE_SERVICE_EMPTY", "Empty response from face verification service.");
            }
            return resp;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "Biometric verification service is currently unavailable: " + ex.getMessage());
        }
    }

    public FaceServiceQualityResponse checkQuality(
        List<String> framesB64,
        String challengeType,
        Double minDetectionConfidence
    ) {
        try {
            var payload = new java.util.HashMap<String, Object>();
            payload.put("frames_b64", framesB64);
            if (challengeType != null) payload.put("challenge_type", challengeType);
            if (minDetectionConfidence != null) payload.put("min_detection_confidence", minDetectionConfidence);
            FaceServiceQualityResponse resp = restClient.post()
                .uri("/api/v1/face/quality")
                .header("X-Service-Token", serviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(FaceServiceQualityResponse.class);
            if (resp == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "FACE_SERVICE_EMPTY", "Empty response from face verification service.");
            }
            return resp;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "Biometric verification service is currently unavailable: " + ex.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> createLivenessSession(String challengeType) {
        try {
            return restClient.post()
                .uri("/api/v1/face/liveness/session")
                .header("X-Service-Token", serviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("challenge_type", challengeType != null ? challengeType : "HEAD_MOTION_OR_BLINK"))
                .retrieve()
                .body(Map.class);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "Biometric liveness service unavailable: " + ex.getMessage());
        }
    }
}
