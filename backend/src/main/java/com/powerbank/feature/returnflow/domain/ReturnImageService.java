package com.powerbank.feature.returnflow.domain;

import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImage;
import com.powerbank.feature.returnflow.data.InspectionImageData;
import com.powerbank.feature.returnflow.data.ReturnStatus;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.returnflow.data.InspectionImageDataRepository;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import com.powerbank.config.CrackMeasureSchema;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.powerbank.shared.Errors.conflict;

/**
 * Stores return photos in the database and keeps only their metadata on the image row.
 * Only JPEG and PNG, up to 5 MB, max 6 per return. The first photo moves the return
 * from AWAITING_PHOTOS into the staff review queue.
 */
@Service
@Transactional
public class ReturnImageService {

    static final int MAX_FILES = 6;
    static final long MAX_BYTES = 5L * 1024 * 1024;
    static final Set<ReturnStatus> OPEN_FOR_UPLOAD = Set.of(ReturnStatus.AWAITING_PHOTOS,
            ReturnStatus.PENDING_REVIEW, ReturnStatus.REQUIRES_MANUAL_REVIEW);

    private final ReturnService returns;
    private final InspectionImageRepository images;
    private final InspectionImageDataRepository blobs;
    private final JdbcTemplate jdbc;
    private final Path root;

    public ReturnImageService(ReturnService returns, InspectionImageRepository images,
                              InspectionImageDataRepository blobs, JdbcTemplate jdbc,
                              @Value("${app.uploads.dir}") String uploadDir) {
        this.returns = returns;
        this.images = images;
        this.blobs = blobs;
        this.jdbc = jdbc;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public List<ImageResponse> upload(long userId, long returnId, List<MultipartFile> files) {
        return upload(userId, returnId, files, null, null);
    }

    /**
     * @param crackPercent what the browser measured on the worst photo, or null when it did not run
     * @param crackRegions number of regions in that same photo
     */
    public List<ImageResponse> upload(long userId, long returnId, List<MultipartFile> files,
                                      Double crackPercent, Integer crackRegions) {
        var ret = returns.owned(userId, returnId);
        if (!OPEN_FOR_UPLOAD.contains(ret.getStatus())) {
            throw conflict("RETURN_NOT_OPEN", "Photos can no longer be added to this return");
        }
        if (files == null || files.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_FILES", "Choose at least one photo");
        }
        long existing = images.countByOwnerTypeAndOwnerId(ImageOwnerType.RETURN, returnId);
        if (existing + files.size() > MAX_FILES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOO_MANY_FILES",
                    "A return can have at most " + MAX_FILES + " photos");
        }

        // Validate every file before writing anything, so a bad file does not leave partial uploads.
        List<byte[]> contents = new ArrayList<>();
        for (MultipartFile f : files) {
            contents.add(validate(f));
        }

        List<ImageResponse> saved = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            MultipartFile f = files.get(i);
            byte[] bytes = contents.get(i);
            boolean png = isPng(bytes);
            String mime = png ? "image/png" : "image/jpeg";
            // The row keeps a stable logical path; the bytes live in inspection_image_data,
            // so a redeploy that replaces the container disk cannot lose the photo.
            String storedPath = "db/returns/" + returnId + "/" + UUID.randomUUID() + (png ? ".png" : ".jpg");
            InspectionImage img = new InspectionImage(ImageOwnerType.RETURN, returnId, storedPath,
                    safeName(f.getOriginalFilename()), mime, bytes.length, userId);
            images.save(img);
            blobs.save(new InspectionImageData(img.getId(), bytes));
            saved.add(new ImageResponse(img.getId(), safeName(f.getOriginalFilename()), mime, bytes.length));
        }
        // The return only reaches the staff queue once at least one photo exists.
        if (ret.getStatus() == ReturnStatus.AWAITING_PHOTOS) {
            ret.setStatus(ReturnStatus.PENDING_REVIEW);
        }
        storeCrackCheck(returnId, crackPercent, crackRegions, saved.size());
        return saved;
    }

    /**
     * Keeps the browser's measurement on the return, so staff see the device
     * condition next to the photos instead of judging them by eye alone. A null
     * percent means the customer's browser did not run the check.
     */
    private void storeCrackCheck(long returnId, Double crackPercent, Integer crackRegions, int photos) {
        if (crackPercent == null || !CrackMeasureSchema.ready) return;
        try {
            double bounded = Math.max(0d, Math.min(100d, crackPercent));
            jdbc.update("UPDATE returns SET crack_percent=?,crack_regions=?,crack_photos=? WHERE id=?",
                    Math.round(bounded * 100d) / 100d, crackRegions, photos, returnId);
        } catch (Exception e) {
            // The photos are already saved; a missing measurement must not fail the upload.
        }
    }

    public StoredImage readForStaff(long returnId, long imageId) {
        returns.ownedForStaff(returnId);
        InspectionImage image = images.findByIdAndOwnerTypeAndOwnerId(imageId, ImageOwnerType.RETURN, returnId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Photo not found"));
        var stored = blobs.findById(imageId);
        if (stored.isPresent()) {
            return new StoredImage(image.getMimeType(), image.getOriginalName(), stored.get().getContent());
        }
        // Rows uploaded before photos moved into the database still point at a file on disk.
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

    private byte[] validate(MultipartFile f) {
        if (f == null || f.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "One of the files is empty");
        }
        if (f.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "Each photo must be 5 MB or smaller");
        }
        String type = f.getContentType();
        if (!"image/jpeg".equals(type) && !"image/png".equals(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_TYPE", "Only JPG and PNG photos are accepted");
        }
        byte[] bytes;
        try {
            bytes = f.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNREADABLE_FILE", "A photo could not be read");
        }
        // Check the real file signature, not only the type the browser sent.
        if (!isJpeg(bytes) && !isPng(bytes)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_TYPE", "The file is not a valid JPG or PNG");
        }
        return bytes;
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 4 && b[0] == (byte) 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    /** Keeps only the file name, without folders, and limits its length. The name is for display only. */
    private static String safeName(String raw) {
        String name = raw == null ? "photo" : raw.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        return name.length() > 200 ? name.substring(0, 200) : name;
    }
}
