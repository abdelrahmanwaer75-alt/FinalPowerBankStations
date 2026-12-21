package com.powerbank.feature.complaint.domain;

import com.powerbank.feature.complaint.presentation.ComplaintResponse;
import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImage;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.admin.domain.AdminAccountService;

/**
 * Customer crack complaints. The browser runs the crack measurement itself, so
 * this service only stores the two photos it receives and opens a maintenance
 * ticket for the staff. Nothing is measured or resized here.
 */
@Service
@Transactional
public class ComplaintService {

    private static final Logger log = LoggerFactory.getLogger(ComplaintService.class);
    static final long MAX_BYTES = 5L * 1024 * 1024;
    static final int MAX_PHOTOS = 6;
    static final int MAX_PER_HOUR = 5;
    private static final long HOUR_MS = 60L * 60L * 1000L;

    private final JdbcTemplate jdbc;
    private final InspectionImageRepository images;
    private final Path root;
    private final Map<String, Deque<Long>> recentByAddress = new ConcurrentHashMap<>();

    public ComplaintService(JdbcTemplate jdbc, InspectionImageRepository images,
                            @Value("${app.uploads.dir}") String uploadDir) {
        this.jdbc = jdbc;
        this.images = images;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    /**
     * The photo owner type list is an ENUM in MySQL. Adding a value is the one
     * schema change this feature needs, and the app already applies its own
     * small schema fixes at start-up (see AdminAccountService). A failure here
     * only disables the new complaint photos, so it never stops the app.
     */
    @PostConstruct
    void ensureComplaintOwnerType() {
        try {
            String type = jdbc.queryForObject(
                    "SELECT COLUMN_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME='inspection_images' AND COLUMN_NAME='owner_type'", String.class);
            if (type != null && !type.toUpperCase(Locale.ROOT).contains("COMPLAINT")) {
                jdbc.execute("ALTER TABLE inspection_images MODIFY owner_type "
                        + "ENUM('RETURN','STATION_INSPECTION','CIRCUIT_BOARD_RECORD','COMPLAINT') NOT NULL");
                log.info("Added COMPLAINT to inspection_images.owner_type");
            }
        } catch (Exception e) {
            log.warn("Could not add COMPLAINT to inspection_images.owner_type: {}", e.getMessage());
        }
    }

    public record Form(Long stationId, String serial, String reporterName, String reporterPhone,
                       String note, String method, double crackPercent, int objectCount, long pixels) {}

    public ComplaintResponse create(String address, Long userId, Form form,
                                    List<MultipartFile> photos, List<MultipartFile> overlays) {
        checkRate(address);
        if (photos == null || photos.isEmpty() || photos.stream().allMatch(f -> f == null || f.isEmpty())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_REQUIRED", "A photo of the device is required.");
        }
        if (photos.size() > MAX_PHOTOS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOO_MANY_FILES",
                    "A complaint can have at most " + MAX_PHOTOS + " photos.");
        }
        // Read every photo before writing anything, so a bad file leaves no partial upload.
        List<byte[]> photoBytes = new ArrayList<>();
        for (MultipartFile file : photos) {
            if (file != null && !file.isEmpty()) photoBytes.add(read(file));
        }
        List<byte[]> overlayBytes = new ArrayList<>();
        if (overlays != null) {
            for (MultipartFile file : overlays) {
                if (file != null && !file.isEmpty()) overlayBytes.add(read(file));
            }
        }

        Long powerBankId = null;
        Long stationId = form.stationId();
        String serial = form.serial() == null ? "" : form.serial().trim().toUpperCase(Locale.ROOT);
        if (!serial.isEmpty()) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, station_id, serial_number FROM powerbanks WHERE UPPER(serial_number)=?", serial);
            if (rows.isEmpty()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "POWERBANK_NOT_FOUND",
                        "No PowerBank has this serial number.");
            }
            Map<String, Object> row = rows.get(0);
            powerBankId = ((Number) row.get("id")).longValue();
            stationId = row.get("station_id") == null ? null : ((Number) row.get("station_id")).longValue();
        } else {
            if (stationId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "COMPLAINT_TARGET_REQUIRED",
                        "Choose a station or type the PowerBank serial number.");
            }
            Integer found = jdbc.queryForObject("SELECT COUNT(*) FROM stations WHERE id=?", Integer.class, stationId);
            if (found == null || found == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "STATION_NOT_FOUND", "Station not found.");
            }
        }

        String priority = form.crackPercent() >= 0.5 || form.objectCount() > 0 ? "HIGH" : "MEDIUM";
        String reference = "CMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        jdbc.update("INSERT INTO maintenance_requests(reference,station_id,powerbank_id,issue_description,priority,status,created_by) "
                        + "VALUES(?,?,?,?,?,'OPEN',?)",
                reference, stationId, powerBankId, describe(form, serial), priority, userId);
        Long requestId = jdbc.queryForObject("SELECT id FROM maintenance_requests WHERE reference=?", Long.class, reference);
        if (requestId == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "COMPLAINT_FAILED", "The complaint could not be saved.");
        }

        for (int i = 0; i < photoBytes.size(); i++) {
            savePhoto(requestId, photoBytes.get(i), "photo-" + (i + 1), userId);
        }
        for (int i = 0; i < overlayBytes.size(); i++) {
            savePhoto(requestId, overlayBytes.get(i), "crack-overlay-" + (i + 1), userId);
        }

        jdbc.update("INSERT INTO maintenance_notes(maintenance_request_id,author_id,note) VALUES(?,?,?)",
                requestId, userId, "شكوى عميل عبر الموقع: " + contact(form));

        String stationName = stationId == null ? null : jdbc.query("SELECT name FROM stations WHERE id=?",
                rs -> rs.next() ? rs.getString(1) : null, stationId);
        String serialNumber = powerBankId == null ? null : jdbc.query("SELECT serial_number FROM powerbanks WHERE id=?",
                rs -> rs.next() ? rs.getString(1) : null, powerBankId);
        return new ComplaintResponse(requestId, reference, priority, stationId, stationName,
                powerBankId, serialNumber, java.time.Instant.now());
    }

    @Transactional(readOnly = true)
    public List<ImageResponse> listImages(long requestId) {
        requireRequest(requestId);
        List<ImageResponse> rows = new ArrayList<>();
        for (InspectionImage img : images.findByOwnerTypeAndOwnerIdOrderByIdAsc(ImageOwnerType.COMPLAINT, requestId)) {
            rows.add(new ImageResponse(img.getId(), img.getOriginalName(), img.getMimeType(), img.getFileSize()));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public StoredImage readImage(long requestId, long imageId) {
        requireRequest(requestId);
        InspectionImage image = images.findByIdAndOwnerTypeAndOwnerId(imageId, ImageOwnerType.COMPLAINT, requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Photo not found"));
        Path file = root.resolve(image.getFilePath()).normalize();
        if (!file.startsWith(root)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Photo not found");
        }
        try {
            return new StoredImage(image.getMimeType(), image.getOriginalName(), Files.readAllBytes(file));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "IMAGE_FILE_MISSING", "The stored photo is not available");
        }
    }

    public record StoredImage(String mimeType, String originalName, byte[] content) {}

    private void requireRequest(long requestId) {
        Integer found = jdbc.queryForObject("SELECT COUNT(*) FROM maintenance_requests WHERE id=?", Integer.class, requestId);
        if (found == null || found == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MAINTENANCE_NOT_FOUND", "Maintenance request not found.");
        }
    }

    private String describe(Form form, String serial) {
        StringBuilder text = new StringBuilder("شكوى تلف من العميل عبر الموقع");
        if (serial != null && !serial.isEmpty()) text.append("\nالرقم التسلسلي: ").append(serial);
        if (form.method() != null && !form.method().isBlank()) {
            text.append("\nالتحليل في المتصفح: ").append(form.method().trim());
        }
        text.append("\nنسبة التشققات: ").append(String.format(Locale.ROOT, "%.2f", form.crackPercent())).append("%");
        text.append(" — الأجسام المكتشفة: ").append(form.objectCount());
        if (form.pixels() > 0) text.append(" — عرض التحليل: ").append(form.pixels()).append(" بكسل");
        if (form.note() != null && !form.note().isBlank()) {
            text.append("\nملاحظة العميل: ").append(trim(form.note(), 1500));
        }
        text.append("\nالمُبلِّغ: ").append(contact(form));
        return text.toString();
    }

    private static String contact(Form form) {
        String name = form.reporterName() == null || form.reporterName().isBlank() ? "غير معروف" : trim(form.reporterName(), 120);
        String phone = form.reporterPhone() == null || form.reporterPhone().isBlank() ? "بدون رقم" : trim(form.reporterPhone(), 40);
        return name + " — " + phone;
    }

    private static String trim(String value, int max) {
        String clean = value.trim();
        return clean.length() > max ? clean.substring(0, max) : clean;
    }

    private void savePhoto(long requestId, byte[] bytes, String baseName, Long userId) {
        boolean png = isPng(bytes);
        String ext = png ? "png" : "jpg";
        Path dir = root.resolve("complaints").resolve(String.valueOf(requestId));
        Path target = dir.resolve(UUID.randomUUID() + "." + ext).normalize();
        if (!target.startsWith(root)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "Invalid file path");
        }
        try {
            Files.createDirectories(dir);
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_FAILED", "The photo could not be saved");
        }
        String relative = "complaints/" + requestId + "/" + target.getFileName();
        images.save(new InspectionImage(ImageOwnerType.COMPLAINT, requestId, relative,
                baseName + "." + ext, png ? "image/png" : "image/jpeg", bytes.length, userId));
    }

    private byte[] read(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "Each photo must be 5 MB or smaller.");
        }
        String type = file.getContentType();
        if (type != null && !"image/jpeg".equals(type) && !"image/png".equals(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_TYPE", "Only JPG and PNG photos are accepted.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNREADABLE_FILE", "The photo could not be read.");
        }
        if (!isJpeg(bytes) && !isPng(bytes)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_TYPE", "The file is not a valid JPG or PNG.");
        }
        return bytes;
    }

    private void checkRate(String address) {
        String key = address == null || address.isBlank() ? "unknown" : address;
        long now = System.currentTimeMillis();
        Deque<Long> hits = recentByAddress.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (hits) {
            while (!hits.isEmpty() && now - hits.peekFirst() > HOUR_MS) hits.pollFirst();
            if (hits.size() >= MAX_PER_HOUR) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_COMPLAINTS",
                        "Too many complaints from this connection. Please try again later.");
            }
            hits.addLast(now);
        }
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 4 && b[0] == (byte) 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }
}
