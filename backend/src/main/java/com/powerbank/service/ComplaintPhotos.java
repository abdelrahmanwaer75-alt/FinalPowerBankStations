package com.powerbank.service;

import com.powerbank.dto.ImageResponse;
import com.powerbank.entity.ImageOwnerType;
import com.powerbank.entity.InspectionImage;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.InspectionImageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The photos a complaint carries: checked when they arrive, written under the
 * upload directory, and read back for the staff who review the request. Nothing
 * here knows what a complaint is.
 */
@Service
@Transactional
public class ComplaintPhotos implements IComplaintPhotos {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MAX_PHOTOS = 6;

    private final InspectionImageRepository images;
    private final Path root;

    public ComplaintPhotos(InspectionImageRepository images,
                           @Value("${app.uploads.dir}") String uploadDir) {
        this.images = images;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    /** Reads and checks one upload, so a bad file is refused before anything is written. */
    @Override
    public byte[] validate(MultipartFile file) {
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

    @Override
    public void save(long requestId, byte[] bytes, String baseName, Long userId) {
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

    @Override
    @Transactional(readOnly = true)
    public List<ImageResponse> list(long requestId) {
        List<ImageResponse> rows = new ArrayList<>();
        for (InspectionImage img : images.findByOwnerTypeAndOwnerIdOrderByIdAsc(ImageOwnerType.COMPLAINT, requestId)) {
            rows.add(new ImageResponse(img.getId(), img.getOriginalName(), img.getMimeType(), img.getFileSize()));
        }
        return rows;
    }

    @Override
    @Transactional(readOnly = true)
    public ComplaintService.StoredImage read(long requestId, long imageId) {
        InspectionImage image = images.findByIdAndOwnerTypeAndOwnerId(imageId, ImageOwnerType.COMPLAINT, requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Photo not found"));
        Path file = root.resolve(image.getFilePath()).normalize();
        if (!file.startsWith(root)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Photo not found");
        }
        try {
            return new ComplaintService.StoredImage(image.getMimeType(), image.getOriginalName(),
                    Files.readAllBytes(file));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "IMAGE_FILE_MISSING", "The stored photo is not available");
        }
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 4 && b[0] == (byte) 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }
}
