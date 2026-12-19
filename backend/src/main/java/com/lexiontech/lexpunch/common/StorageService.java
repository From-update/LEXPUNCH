package com.lexiontech.lexpunch.common;

import org.springframework.web.multipart.MultipartFile;

public interface StorageService {
    String storePrivateFile(String tenantFolder, MultipartFile file);
    byte[] readPrivateFile(String storageKey);
    void deletePrivateFile(String storageKey);
}
