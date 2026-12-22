package com.powerbank.feature.complaint.domain;

import com.powerbank.feature.complaint.presentation.ComplaintResponse;
import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImage;
import com.powerbank.feature.returnflow.data.InspectionImageData;
import com.powerbank.feature.returnflow.data.InspectionImageDataRepository;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataAccessException;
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
 * this service only stores the photos it receives and opens a maintenance
 * ticket for the staff. Nothing is measured or resized here.
 *
 * The measured numbers are kept in their own columns (see CrackMeasureSchema)
 * so staff can sort and report on them; they are also written into the ticket
 * description, which is what a person reads first.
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
    private final InspectionImageDataRepository blobs;
    private final Path root;
    private final Map<String, Deque<Long>> recentByAddress = new ConcurrentHashMap<>();

    public ComplaintService(JdbcTemplate jdbc, InspectionImageRepository images,
                            InspectionImageDataRepository blobs,
                            @Value("${app.uploads.dir}") String uploadDir) {
        this.jdbc = jdbc;
        this.images = images;
        this.blobs = blobs;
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

    /**
     * @param crackPercent percent of the worst photo marked as crack
     * @param largestRegionPercent percent of that same photo covered by its largest region
     * @param objectCount number of regions found in that same photo
     * @param pixels width of the analysed photo, in pixels
     */
    public record Form(Long stationId, String serial, String reporterName, String reporterPhone,
                       String note, String method, double crackPercent, int objectCount,
                       double largestRegionPercent, long pixels) {}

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

        String priority = CrackSeverity.of(form.crackPercent(), form.largestRegionPercent(), form.objectCount());
        String reference = "CMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        insertRequest(reference, stationId, powerBankId, describe(form, serial), priority, userId,
                form, photoBytes.size());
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
        var stored = blobs.findById(imageId);
        if (stored.isPresent()) {
            return new StoredImage(image.getMimeType(), image.getOriginalName(), stored.get().getContent());
        }
        // Complaints sent before the photos moved into the database still sit on the disk.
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

    /**
     * Stores the ticket with the measured numbers when the columns exist, and falls
     * back to the plain ticket when the schema fix could not add them. A customer's
     * complaint must never fail because a reporting column is missing.
     */
    private void insertRequest(String reference, Long stationId, Long powerBankId, String description,
                               String priority, Long userId, Form form, int photoCount) {
        try {
            jdbc.update("INSERT INTO maintenance_requests(reference,station_id,powerbank_id,issue_description,"
                            + "priority,status,created_by,crack_percent,crack_regions,crack_largest_area_pct,"
                            + "crack_photos,analysis_width,crack_method) VALUES(?,?,?,?,?,'OPEN',?,?,?,?,?,?,?)",
                    reference, stationId, powerBankId, description, priority, userId,
                    percent(form.crackPercent()), form.objectCount(), percent(form.largestRegionPercent()),
                    photoCount, form.pixels() > 0 ? form.pixels() : null, method(form));
        } catch (DataAccessException e) {
            log.warn("Could not store the crack numbers, keeping the plain ticket: {}", e.getMessage());
            jdbc.update("INSERT INTO maintenance_requests(reference,station_id,powerbank_id,issue_description,"
                            + "priority,status,created_by) VALUES(?,?,?,?,?,'OPEN',?)",
                    reference, stationId, powerBankId, description, priority, userId);
        }
    }

    /** The column is DECIMAL(5,2); the browser sends a long float. */
    private static double percent(double value) {
        double bounded = Math.max(0d, Math.min(100d, value));
        return Math.round(bounded * 100d) / 100d;
    }

    private static String method(Form form) {
        String raw = form.method() == null ? "" : form.method().trim();
        if (raw.isEmpty()) return null;
        return raw.length() > 40 ? raw.substring(0, 40) : raw;
    }

    private String describe(Form form, String serial) {
        StringBuilder text = new StringBuilder("شكوى تلف من العميل عبر الموقع");
        if (serial != null && !serial.isEmpty()) text.append("\nالرقم التسلسلي: ").append(serial);
        if (form.method() != null && !form.method().isBlank()) {
            text.append("\nالتحليل في المتصفح: ").append(form.method().trim());
        }
        text.append("\nنسبة التشققات: ").append(String.format(Locale.ROOT, "%.2f", form.crackPercent())).append("%");
        text.append(" — الأجسام المكتشفة: ").append(form.objectCount());
        if (form.largestRegionPercent() > 0) {
            text.append(" — أكبر منطقة: ").append(String.format(Locale.ROOT, "%.2f", form.largestRegionPercent())).append("%");
        }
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

    /**
     * The photo goes into the database, not onto the container disk: Railway
     * replaces the disk on every deploy, and a complaint photo that outlives its
     * row is the one thing staff cannot recover. The row keeps a logical path,
     * the same way return photos do.
     */
    private void savePhoto(long requestId, byte[] bytes, String baseName, Long userId) {
        boolean png = isPng(bytes);
        String ext = png ? "png" : "jpg";
        String relative = "db/complaints/" + requestId + "/" + UUID.randomUUID() + "." + ext;
        InspectionImage image = images.save(new InspectionImage(ImageOwnerType.COMPLAINT, requestId, relative,
                baseName + "." + ext, png ? "image/png" : "image/jpeg", bytes.length, userId));
        blobs.save(new InspectionImageData(image.getId(), bytes));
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
