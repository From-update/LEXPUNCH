package com.lexiontech.lexpunch.common;

import com.lexiontech.lexpunch.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "lexpunch.storage.provider", havingValue = "s3")
public class S3StorageService implements StorageService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "application/pdf", "image/jpeg", "image/png", "image/webp"
    );

    private final S3Client s3Client;
    private final String bucket;

    public S3StorageService(AppProperties props) {
        this.bucket = props.storage().s3Bucket();
        this.s3Client = S3Client.builder()
            .region(Region.of(props.storage().awsRegion()))
            .build();
    }

    @Override
    public String storePrivateFile(String tenantFolder, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("EMPTY_FILE", "Uploaded file is empty.");
        }
        String ct = file.getContentType();
        if (ct == null || !ALLOWED_CONTENT_TYPES.contains(ct.toLowerCase())) {
            throw new BusinessRuleException("UNSUPPORTED_FILE_TYPE", "Only PDF, JPEG, PNG, or WEBP files are permitted.");
        }
        String key = tenantFolder.replaceAll("[^a-zA-Z0-9/_-]", "") + "/" + UUID.randomUUID();
        try {
            s3Client.putObject(
                PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType(ct)
                    .serverSideEncryption(ServerSideEncryption.AES256)
                    .build(),
                RequestBody.fromBytes(file.getBytes())
            );
            return key;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to upload private file to S3", ex);
        }
    }

    @Override
    public byte[] readPrivateFile(String storageKey) {
        return s3Client.getObjectAsBytes(
            GetObjectRequest.builder().bucket(bucket).key(storageKey).build()
        ).asByteArray();
    }

    @Override
    public void deletePrivateFile(String storageKey) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(storageKey).build());
    }
}
