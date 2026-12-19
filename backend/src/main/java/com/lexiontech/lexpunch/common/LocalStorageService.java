package com.lexiontech.lexpunch.common;

import com.lexiontech.lexpunch.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "lexpunch.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "application/pdf", "image/jpeg", "image/png", "image/webp"
    );

    private final Path rootDir;

    public LocalStorageService(AppProperties props) {
        this.rootDir = Paths.get(props.storage().localPath()).toAbsolutePath().normalize();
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
        String cleanFolder = tenantFolder.replaceAll("[^a-zA-Z0-9/_-]", "");
        String ext = switch (ct.toLowerCase()) {
            case "application/pdf" -> ".pdf";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
        String key = cleanFolder + "/" + UUID.randomUUID() + ext;
        Path target = rootDir.resolve(key).normalize();
        if (!target.startsWith(rootDir)) {
            throw new BusinessRuleException("INVALID_PATH", "Invalid storage path.");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, file.getBytes());
            return key;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store private file", ex);
        }
    }

    @Override
    public byte[] readPrivateFile(String storageKey) {
        Path target = rootDir.resolve(storageKey).normalize();
        if (!target.startsWith(rootDir) || !Files.exists(target)) {
            throw new ResourceNotFoundException("Stored document not found.");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read private file", ex);
        }
    }

    @Override
    public void deletePrivateFile(String storageKey) {
        Path target = rootDir.resolve(storageKey).normalize();
        if (target.startsWith(rootDir)) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {}
        }
    }
}
