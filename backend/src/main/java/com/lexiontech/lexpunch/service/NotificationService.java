package com.lexiontech.lexpunch.service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.domain.DeviceEntity;
import com.lexiontech.lexpunch.domain.NotificationEntity;
import com.lexiontech.lexpunch.repository.DeviceRepository;
import com.lexiontech.lexpunch.repository.NotificationRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileInputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final DeviceRepository deviceRepository;
    private final AppProperties appProperties;
    private boolean fcmReady = false;

    public NotificationService(
        NotificationRepository notificationRepository,
        DeviceRepository deviceRepository,
        AppProperties appProperties
    ) {
        this.notificationRepository = notificationRepository;
        this.deviceRepository = deviceRepository;
        this.appProperties = appProperties;
    }

    @PostConstruct
    void initFirebase() {
        if (!appProperties.firebase().enabled()) {
            return;
        }
        String credsPath = appProperties.firebase().credentialsPath();
        if (credsPath == null || credsPath.isBlank()) {
            log.warn("FIREBASE_ENABLED is true but FIREBASE_CREDENTIALS_PATH is empty; push notifications pending credentials.");
            return;
        }
        try (FileInputStream stream = new FileInputStream(credsPath)) {
            if (FirebaseApp.getApps().isEmpty()) {
                FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(stream))
                    .build();
                FirebaseApp.initializeApp(options);
            }
            this.fcmReady = true;
            log.info("Firebase Cloud Messaging initialized successfully.");
        } catch (Exception ex) {
            log.error("Failed to initialize Firebase Admin SDK: {}", ex.getMessage());
        }
    }

    @Transactional
    public NotificationEntity sendToEmployeeUser(
        UUID companyId,
        UUID userId,
        UUID employeeId,
        String title,
        String body,
        String category,
        String referenceType,
        UUID referenceId
    ) {
        NotificationEntity n = new NotificationEntity();
        n.setCompanyId(companyId);
        n.setUserId(userId);
        n.setTitle(title);
        n.setBody(body);
        n.setCategory(category);
        n.setReferenceType(referenceType);
        n.setReferenceId(referenceId);
        n = notificationRepository.save(n);

        if (fcmReady && companyId != null && employeeId != null) {
            List<DeviceEntity> devices = deviceRepository.findByCompanyIdAndEmployeeIdAndRevokedFalse(companyId, employeeId);
            boolean sentAny = false;
            for (DeviceEntity d : devices) {
                if (d.getFcmToken() != null && !d.getFcmToken().isBlank()) {
                    try {
                        Message msg = Message.builder()
                            .setToken(d.getFcmToken())
                            .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                            .putData("category", category)
                            .build();
                        FirebaseMessaging.getInstance().send(msg);
                        sentAny = true;
                    } catch (Exception ex) {
                        log.warn("FCM dispatch failed for device {}: {}", d.getId(), ex.getMessage());
                    }
                }
            }
            if (sentAny) {
                n.setPushDispatched(true);
                n.setPushDispatchedAt(Instant.now());
                n = notificationRepository.save(n);
            }
        }
        return n;
    }

    @Transactional(readOnly = true)
    public Page<NotificationEntity> listForUser(UUID userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationEntity markRead(UUID notificationId, UUID userId) {
        NotificationEntity n = notificationRepository.findByIdAndUserId(notificationId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(Instant.now());
            n = notificationRepository.save(n);
        }
        return n;
    }
}
