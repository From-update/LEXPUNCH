package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.domain.CompanyEntity;
import com.lexiontech.lexpunch.domain.EmployeeEntity;
import com.lexiontech.lexpunch.dto.BiometricDtos.CompanyMediaStatsDto;
import com.lexiontech.lexpunch.dto.BiometricDtos.MediaCaptureItemDto;
import com.lexiontech.lexpunch.repository.CompanyRepository;
import com.lexiontech.lexpunch.repository.EmployeeRepository;
import org.springframework.stereotype.Service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.stream.Stream;

/**
 * Storage-efficient & low-memory archive for captured face enrollment and attendance images.
 * Directory layout: media/<CompanyName>_<companyShortId>/<EmployeeName>_<employeeId>/<category>_<timestamp>_<sha8>.webp
 */
@Service
public class MediaArchiveService {

    private static final DateTimeFormatter TS_FMT =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    private final Path mediaRoot;
    private final int maxImagesPerEmployee;
    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;

    public MediaArchiveService(
        AppProperties properties,
        CompanyRepository companyRepository,
        EmployeeRepository employeeRepository
    ) {
        this.mediaRoot = Paths.get(properties.storage().mediaPath()).toAbsolutePath().normalize();
        this.maxImagesPerEmployee = Math.max(10, properties.storage().maxImagesPerEmployee());
        this.companyRepository = companyRepository;
        this.employeeRepository = employeeRepository;
    }

    public String storeCapturedFace(
        UUID companyId,
        EmployeeEntity employee,
        String category,
        String compressedWebpB64,
        String rawFallbackB64
    ) {
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        EncodedPayload payload = resolveCompactPayload(compressedWebpB64, rawFallbackB64);
        if (payload == null || payload.bytes().length == 0) {
            return null;
        }

        Path companyDir = resolveCompanyDir(company);
        Path employeeDir = resolveEmployeeDir(companyDir, employee);
        try {
            Files.createDirectories(employeeDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to create employee media directory", ex);
        }

        String sha8 = sha256Prefix8(payload.bytes());
        String cleanCategory = sanitizeSegment(category, "capture").toLowerCase();

        // Content-addressable deduplication: skip writing duplicate bytes within same employee folder
        try (Stream<Path> existing = Files.list(employeeDir)) {
            Optional<Path> dup = existing
                .filter(Files::isRegularFile)
                .filter(p -> p.getFileName().toString().contains("_" + sha8 + "." + payload.ext()))
                .findFirst();
            if (dup.isPresent()) {
                return toRelativeKey(dup.get());
            }
        } catch (IOException ignored) {}

        String filename = cleanCategory + "_" + TS_FMT.format(Instant.now()) + "_" + sha8 + "." + payload.ext();
        Path target = employeeDir.resolve(filename).normalize();
        if (!target.startsWith(employeeDir)) {
            throw new BusinessRuleException("INVALID_MEDIA_PATH", "Invalid target path for captured media.");
        }

        try {
            Files.write(target, payload.bytes());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write compressed face capture", ex);
        }

        pruneEmployeeHistory(employeeDir, company.getBiometricRetentionDays());
        return toRelativeKey(target);
    }

    public List<MediaCaptureItemDto> listEmployeeMedia(UUID companyId, UUID employeeId) {
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));

        Path employeeDir = resolveEmployeeDir(resolveCompanyDir(company), emp);
        if (!Files.isDirectory(employeeDir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(employeeDir)) {
            return files
                .filter(Files::isRegularFile)
                .map(this::toItemDto)
                .sorted(Comparator.comparing(MediaCaptureItemDto::capturedAt).reversed())
                .toList();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to inspect employee media directory", ex);
        }
    }

    public byte[] readCompanyMediaFile(UUID companyId, String relativeKey) {
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        Path companyDir = resolveCompanyDir(company);
        Path target = mediaRoot.resolve(relativeKey).normalize();
        if (!target.startsWith(companyDir) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Captured media file not found.");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read captured media file", ex);
        }
    }

    public CompanyMediaStatsDto getCompanyStats(UUID companyId) {
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        Path companyDir = resolveCompanyDir(company);
        if (!Files.isDirectory(companyDir)) {
            return new CompanyMediaStatsDto(
                mediaRoot.toString(),
                companyDir.getFileName().toString(),
                "WEBP_320PX_Q58_DEDUP",
                0, 0, 0
            );
        }
        long count = 0;
        long bytes = 0;
        long empFolders = 0;
        try (Stream<Path> dirs = Files.list(companyDir)) {
            empFolders = dirs.filter(Files::isDirectory).count();
        } catch (IOException ignored) {}

        try (Stream<Path> walk = Files.walk(companyDir, 3)) {
            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                count++;
                try {
                    bytes += Files.size(p);
                } catch (IOException ignored) {}
            }
        } catch (IOException ignored) {}

        return new CompanyMediaStatsDto(
            mediaRoot.toString(),
            companyDir.getFileName().toString(),
            "WEBP_320PX_Q58_DEDUP",
            count,
            bytes,
            empFolders
        );
    }

    public void purgeEmployeeMedia(UUID companyId, EmployeeEntity employee) {
        companyRepository.findByIdAndDeletedAtIsNull(companyId).ifPresent(company -> {
            Path employeeDir = resolveEmployeeDir(resolveCompanyDir(company), employee);
            if (!Files.isDirectory(employeeDir)) return;
            try (Stream<Path> walk = Files.walk(employeeDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {}
                });
            } catch (IOException ignored) {}
        });
    }

    private void pruneEmployeeHistory(Path employeeDir, int retentionDays) {
        Instant cutoff = Instant.now().minus(Math.max(1, retentionDays), ChronoUnit.DAYS);
        try (Stream<Path> files = Files.list(employeeDir)) {
            List<Path> punchCaptures = new ArrayList<>();
            for (Path p : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                String name = p.getFileName().toString();
                if (name.startsWith("enroll_")) {
                    continue;
                }
                Instant mtime = Files.getLastModifiedTime(p).toInstant();
                if (mtime.isBefore(cutoff)) {
                    Files.deleteIfExists(p);
                } else {
                    punchCaptures.add(p);
                }
            }
            if (punchCaptures.size() > maxImagesPerEmployee) {
                punchCaptures.sort(Comparator.comparing(p -> {
                    try {
                        return Files.getLastModifiedTime(p).toInstant();
                    } catch (IOException e) {
                        return Instant.EPOCH;
                    }
                }));
                int toRemove = punchCaptures.size() - maxImagesPerEmployee;
                for (int i = 0; i < toRemove; i++) {
                    Files.deleteIfExists(punchCaptures.get(i));
                }
            }
        } catch (IOException ignored) {}
    }

    private Path resolveCompanyDir(CompanyEntity company) {
        String shortId = company.getId().toString().substring(0, 8);
        String folder = sanitizeSegment(company.getName(), "company") + "_" + shortId;
        Path dir = mediaRoot.resolve(folder).normalize();
        if (!dir.startsWith(mediaRoot)) {
            throw new BusinessRuleException("INVALID_MEDIA_PATH", "Invalid company media path.");
        }
        return dir;
    }

    private Path resolveEmployeeDir(Path companyDir, EmployeeEntity employee) {
        String folder = sanitizeSegment(employee.getFullName(), "employee") + "_" + employee.getId();
        Path dir = companyDir.resolve(folder).normalize();
        if (!dir.startsWith(companyDir)) {
            throw new BusinessRuleException("INVALID_MEDIA_PATH", "Invalid employee media path.");
        }
        return dir;
    }

    private MediaCaptureItemDto toItemDto(Path path) {
        String name = path.getFileName().toString();
        String category = name.contains("_") ? name.substring(0, name.indexOf('_')).toUpperCase() : "CAPTURE";
        String format = name.endsWith(".webp") ? "WEBP" : "JPEG";
        long size = 0;
        Instant ts = Instant.now();
        try {
            size = Files.size(path);
            ts = Files.getLastModifiedTime(path).toInstant();
        } catch (IOException ignored) {}
        return new MediaCaptureItemDto(toRelativeKey(path), name, category, format, size, ts);
    }

    private String toRelativeKey(Path file) {
        return mediaRoot.relativize(file).toString().replace('\\', '/');
    }

    private record EncodedPayload(byte[] bytes, String ext) {}

    private EncodedPayload resolveCompactPayload(String compressedWebpB64, String rawFallbackB64) {
        if (compressedWebpB64 != null && !compressedWebpB64.isBlank()) {
            try {
                byte[] decoded = decodeBase64(compressedWebpB64);
                if (decoded.length > 0) {
                    return new EncodedPayload(decoded, "webp");
                }
            } catch (IllegalArgumentException ignored) {}
        }
        if (rawFallbackB64 == null || rawFallbackB64.isBlank()) {
            return null;
        }
        try {
            byte[] raw = decodeBase64(rawFallbackB64);
            byte[] compactJpg = compressImageFallbackJpeg(raw);
            return compactJpg != null ? new EncodedPayload(compactJpg, "jpg") : new EncodedPayload(raw, "jpg");
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private byte[] compressImageFallbackJpeg(byte[] raw) {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(raw);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            BufferedImage src = ImageIO.read(bais);
            if (src == null) return null;
            int w = src.getWidth();
            int h = src.getHeight();
            int maxEdge = 320;
            BufferedImage target = src;
            if (Math.max(w, h) > maxEdge) {
                double scale = (double) maxEdge / Math.max(w, h);
                int nw = Math.max(1, (int) Math.round(w * scale));
                int nh = Math.max(1, (int) Math.round(h * scale));
                target = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = target.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(src, 0, 0, nw, nh, null);
                g.dispose();
            } else if (src.getType() != BufferedImage.TYPE_INT_RGB) {
                target = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = target.createGraphics();
                g.drawImage(src, 0, 0, null);
                g.dispose();
            }
            Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
            if (!writers.hasNext()) return null;
            ImageWriter writer = writers.next();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                ImageWriteParam param = writer.getDefaultWriteParam();
                if (param.canWriteCompressed()) {
                    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    param.setCompressionQuality(0.60f);
                }
                writer.write(null, new IIOImage(target, null, null), param);
            } finally {
                writer.dispose();
            }
            return baos.toByteArray();
        } catch (IOException ex) {
            return null;
        }
    }

    private static byte[] decodeBase64(String input) {
        String clean = input.contains(",") ? input.substring(input.indexOf(',') + 1) : input;
        return Base64.getDecoder().decode(clean.trim());
    }

    private static String sanitizeSegment(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        String cleaned = value.trim().replaceAll("[^a-zA-Z0-9._-]+", "_").replaceAll("^_+|_+$", "");
        return cleaned.isBlank() ? fallback : (cleaned.length() > 64 ? cleaned.substring(0, 64) : cleaned);
    }

    private static String sha256Prefix8(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return sb.toString();
        } catch (Exception ex) {
            return UUID.randomUUID().toString().substring(0, 8);
        }
    }
}
