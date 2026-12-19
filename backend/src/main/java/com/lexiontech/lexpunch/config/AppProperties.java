package com.lexiontech.lexpunch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "lexpunch")
public class AppProperties {

    private Cors cors = new Cors();
    private Jwt jwt = new Jwt();
    private Biometric biometric = new Biometric();
    private FaceService faceService = new FaceService();
    private Storage storage = new Storage();
    private Razorpay razorpay = new Razorpay();
    private Firebase firebase = new Firebase();
    private RateLimit rateLimit = new RateLimit();
    private Bootstrap bootstrap = new Bootstrap();

    public AppProperties() {}

    public AppProperties(
        Cors cors, Jwt jwt, Biometric biometric, FaceService faceService,
        Storage storage, Razorpay razorpay, Firebase firebase,
        RateLimit rateLimit, Bootstrap bootstrap
    ) {
        this.cors = cors != null ? cors : new Cors();
        this.jwt = jwt != null ? jwt : new Jwt();
        this.biometric = biometric != null ? biometric : new Biometric();
        this.faceService = faceService != null ? faceService : new FaceService();
        this.storage = storage != null ? storage : new Storage();
        this.razorpay = razorpay != null ? razorpay : new Razorpay();
        this.firebase = firebase != null ? firebase : new Firebase();
        this.rateLimit = rateLimit != null ? rateLimit : new RateLimit();
        this.bootstrap = bootstrap != null ? bootstrap : new Bootstrap();
    }

    public Cors getCors() { return cors; }
    public void setCors(Cors cors) { this.cors = cors; }
    public Cors cors() { return cors; }

    public Jwt getJwt() { return jwt; }
    public void setJwt(Jwt jwt) { this.jwt = jwt; }
    public Jwt jwt() { return jwt; }

    public Biometric getBiometric() { return biometric; }
    public void setBiometric(Biometric biometric) { this.biometric = biometric; }
    public Biometric biometric() { return biometric; }

    public FaceService getFaceService() { return faceService; }
    public void setFaceService(FaceService faceService) { this.faceService = faceService; }
    public FaceService faceService() { return faceService; }

    public Storage getStorage() { return storage; }
    public void setStorage(Storage storage) { this.storage = storage; }
    public Storage storage() { return storage; }

    public Razorpay getRazorpay() { return razorpay; }
    public void setRazorpay(Razorpay razorpay) { this.razorpay = razorpay; }
    public Razorpay razorpay() { return razorpay; }

    public Firebase getFirebase() { return firebase; }
    public void setFirebase(Firebase firebase) { this.firebase = firebase; }
    public Firebase firebase() { return firebase; }

    public RateLimit getRateLimit() { return rateLimit; }
    public void setRateLimit(RateLimit rateLimit) { this.rateLimit = rateLimit; }
    public RateLimit rateLimit() { return rateLimit; }

    public Bootstrap getBootstrap() { return bootstrap; }
    public void setBootstrap(Bootstrap bootstrap) { this.bootstrap = bootstrap; }
    public Bootstrap bootstrap() { return bootstrap; }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173");
        public Cors() {}
        public Cors(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
        public List<String> allowedOrigins() { return allowedOrigins; }
    }

    public static class Jwt {
        private String secret = "dev-only-change-in-production-lexpunch-256-bit-signing-secret-key-2026";
        private long accessExpirySeconds = 900;
        private long refreshExpirySeconds = 2592000;
        public Jwt() {}
        public Jwt(String secret, long accessExpirySeconds, long refreshExpirySeconds) {
            this.secret = secret;
            this.accessExpirySeconds = accessExpirySeconds;
            this.refreshExpirySeconds = refreshExpirySeconds;
        }
        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public String secret() { return secret; }
        public long getAccessExpirySeconds() { return accessExpirySeconds; }
        public void setAccessExpirySeconds(long accessExpirySeconds) { this.accessExpirySeconds = accessExpirySeconds; }
        public long accessExpirySeconds() { return accessExpirySeconds; }
        public long getRefreshExpirySeconds() { return refreshExpirySeconds; }
        public void setRefreshExpirySeconds(long refreshExpirySeconds) { this.refreshExpirySeconds = refreshExpirySeconds; }
        public long refreshExpirySeconds() { return refreshExpirySeconds; }
    }

    public static class Biometric {
        private String encryptionKey = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
        private int maxFailedAttempts = 5;
        private int lockoutMinutes = 15;
        public Biometric() {}
        public Biometric(String encryptionKey, int maxFailedAttempts, int lockoutMinutes) {
            this.encryptionKey = encryptionKey;
            this.maxFailedAttempts = maxFailedAttempts;
            this.lockoutMinutes = lockoutMinutes;
        }
        public String getEncryptionKey() { return encryptionKey; }
        public void setEncryptionKey(String encryptionKey) { this.encryptionKey = encryptionKey; }
        public String encryptionKey() { return encryptionKey; }
        public int getMaxFailedAttempts() { return maxFailedAttempts; }
        public void setMaxFailedAttempts(int maxFailedAttempts) { this.maxFailedAttempts = maxFailedAttempts; }
        public int maxFailedAttempts() { return maxFailedAttempts; }
        public int getLockoutMinutes() { return lockoutMinutes; }
        public void setLockoutMinutes(int lockoutMinutes) { this.lockoutMinutes = lockoutMinutes; }
        public int lockoutMinutes() { return lockoutMinutes; }
    }

    public static class FaceService {
        private String baseUrl = "http://localhost:8000";
        private String serviceToken = "change_me_internal_face_service_token";
        private int timeoutSeconds = 15;
        public FaceService() {}
        public FaceService(String baseUrl, String serviceToken, int timeoutSeconds) {
            this.baseUrl = baseUrl;
            this.serviceToken = serviceToken;
            this.timeoutSeconds = timeoutSeconds;
        }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String baseUrl() { return baseUrl; }
        public String getServiceToken() { return serviceToken; }
        public void setServiceToken(String serviceToken) { this.serviceToken = serviceToken; }
        public String serviceToken() { return serviceToken; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
        public int timeoutSeconds() { return timeoutSeconds; }
    }

    public static class Storage {
        private String provider = "local";
        private String localPath = "./storage";
        private String mediaPath = "./media";
        private int maxImagesPerEmployee = 200;
        private String s3Bucket = "";
        private String awsRegion = "ap-south-1";
        public Storage() {}
        public Storage(String provider, String localPath, String s3Bucket, String awsRegion) {
            this.provider = provider;
            this.localPath = localPath;
            this.s3Bucket = s3Bucket;
            this.awsRegion = awsRegion;
        }
        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public String provider() { return provider; }
        public String getLocalPath() { return localPath; }
        public void setLocalPath(String localPath) { this.localPath = localPath; }
        public String localPath() { return localPath; }
        public String getMediaPath() { return mediaPath; }
        public void setMediaPath(String mediaPath) { this.mediaPath = mediaPath; }
        public String mediaPath() { return mediaPath; }
        public int getMaxImagesPerEmployee() { return maxImagesPerEmployee; }
        public void setMaxImagesPerEmployee(int maxImagesPerEmployee) { this.maxImagesPerEmployee = maxImagesPerEmployee; }
        public int maxImagesPerEmployee() { return maxImagesPerEmployee; }
        public String getS3Bucket() { return s3Bucket; }
        public void setS3Bucket(String s3Bucket) { this.s3Bucket = s3Bucket; }
        public String s3Bucket() { return s3Bucket; }
        public String getAwsRegion() { return awsRegion; }
        public void setAwsRegion(String awsRegion) { this.awsRegion = awsRegion; }
        public String awsRegion() { return awsRegion; }
    }

    public static class Razorpay {
        private String keyId = "";
        private String keySecret = "";
        private String webhookSecret = "";
        public Razorpay() {}
        public Razorpay(String keyId, String keySecret, String webhookSecret) {
            this.keyId = keyId;
            this.keySecret = keySecret;
            this.webhookSecret = webhookSecret;
        }
        public String getKeyId() { return keyId; }
        public void setKeyId(String keyId) { this.keyId = keyId; }
        public String keyId() { return keyId; }
        public String getKeySecret() { return keySecret; }
        public void setKeySecret(String keySecret) { this.keySecret = keySecret; }
        public String keySecret() { return keySecret; }
        public String getWebhookSecret() { return webhookSecret; }
        public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
        public String webhookSecret() { return webhookSecret; }
    }

    public static class Firebase {
        private boolean enabled = false;
        private String credentialsPath = "";
        public Firebase() {}
        public Firebase(boolean enabled, String credentialsPath) {
            this.enabled = enabled;
            this.credentialsPath = credentialsPath;
        }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public boolean enabled() { return enabled; }
        public String getCredentialsPath() { return credentialsPath; }
        public void setCredentialsPath(String credentialsPath) { this.credentialsPath = credentialsPath; }
        public String credentialsPath() { return credentialsPath; }
    }

    public static class RateLimit {
        private boolean enabled = true;
        private int requestsPerMinute = 180;
        public RateLimit() {}
        public RateLimit(boolean enabled, int requestsPerMinute) {
            this.enabled = enabled;
            this.requestsPerMinute = requestsPerMinute;
        }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public boolean enabled() { return enabled; }
        public int getRequestsPerMinute() { return requestsPerMinute; }
        public void setRequestsPerMinute(int requestsPerMinute) { this.requestsPerMinute = requestsPerMinute; }
        public int requestsPerMinute() { return requestsPerMinute; }
    }

    public static class Bootstrap {
        private String superAdminEmail = "";
        private String superAdminPassword = "";
        public Bootstrap() {}
        public Bootstrap(String superAdminEmail, String superAdminPassword) {
            this.superAdminEmail = superAdminEmail;
            this.superAdminPassword = superAdminPassword;
        }
        public String getSuperAdminEmail() { return superAdminEmail; }
        public void setSuperAdminEmail(String superAdminEmail) { this.superAdminEmail = superAdminEmail; }
        public String superAdminEmail() { return superAdminEmail; }
        public String getSuperAdminPassword() { return superAdminPassword; }
        public void setSuperAdminPassword(String superAdminPassword) { this.superAdminPassword = superAdminPassword; }
        public String superAdminPassword() { return superAdminPassword; }
    }
}
