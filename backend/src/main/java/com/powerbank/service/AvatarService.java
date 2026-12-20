package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * The customer's profile photo: one per account, replaced on upload.
 * The bytes are kept in the database so a redeploy cannot lose the photo, and
 * the row carries a revision so the browser can tell one photo from the next.
 */
@Service
public class AvatarService implements IAvatarService {

    static final long MAX_BYTES = 2L * 1024 * 1024;

    private final JdbcTemplate jdbc;

    public AvatarService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The current photo revision, or null when the customer has no photo. */
    public String version(long userId) {
        List<Integer> rows = jdbc.queryForList(
                "SELECT revision FROM customer_avatars WHERE user_id = ?", Integer.class, userId);
        return rows.isEmpty() || rows.get(0) == null ? null : String.valueOf(rows.get(0));
    }

    /** Stores the photo, replacing any earlier one, and returns the new revision. */
    public String save(long userId, MultipartFile file) {
        byte[] bytes = validate(file);
        boolean png = isPng(bytes);
        String mime = png ? "image/png" : "image/jpeg";
        jdbc.update("INSERT INTO customer_avatars (user_id, mime_type, file_size, revision, content, updated_at) "
                        + "VALUES (?, ?, ?, 1, ?, CURRENT_TIMESTAMP) "
                        + "ON DUPLICATE KEY UPDATE mime_type = VALUES(mime_type), file_size = VALUES(file_size), "
                        + "content = VALUES(content), revision = revision + 1, updated_at = CURRENT_TIMESTAMP",
                userId, mime, bytes.length, bytes);
        return version(userId);
    }

    public Stored read(long userId) {
        List<Stored> rows = jdbc.query(
                "SELECT mime_type, content FROM customer_avatars WHERE user_id = ?",
                (rs, i) -> new Stored(rs.getString("mime_type"), rs.getBytes("content")), userId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AVATAR_NOT_FOUND", "No profile photo is set");
        }
        return rows.get(0);
    }

    public void remove(long userId) {
        jdbc.update("DELETE FROM customer_avatars WHERE user_id = ?", userId);
    }

    public record Stored(String mimeType, byte[] content) {}

    private byte[] validate(MultipartFile f) {
        if (f == null || f.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "Choose a photo first");
        }
        if (f.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "The photo must be 2 MB or smaller");
        }
        String type = f.getContentType();
        if (type != null && !"image/jpeg".equals(type) && !"image/png".equals(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_TYPE", "Only JPG and PNG photos are accepted");
        }
        byte[] bytes;
        try {
            bytes = f.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNREADABLE_FILE", "The photo could not be read");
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
}
