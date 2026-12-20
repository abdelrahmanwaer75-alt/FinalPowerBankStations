package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/** The transfer photo a customer attaches to a top-up request. */
@Service
public class WalletReceiptService implements IWalletReceiptService {

    static final long MAX_BYTES = 5L * 1024 * 1024;

    private final JdbcTemplate jdbc;

    public WalletReceiptService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Stored(String mime, byte[] bytes) {}

    /** Only the customer who asked, and only while the request is still open. */
    public void save(long userId, long topUpId, MultipartFile file) {
        List<String> rows = jdbc.queryForList(
                "SELECT status FROM wallet_topups WHERE id = ? AND user_id = ?", String.class, topUpId, userId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TOPUP_NOT_FOUND", "Top-up request not found");
        }
        if (!"PENDING".equals(rows.get(0))) {
            throw new ApiException(HttpStatus.CONFLICT, "TOPUP_DECIDED",
                    "That request is already decided, so its photo cannot change.");
        }
        byte[] bytes;
        try {
            bytes = file == null ? new byte[0] : file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_UNREADABLE", "That file could not be read.");
        }
        if (bytes.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_EMPTY", "Choose the photo of the transfer.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_TOO_LARGE", "The photo must be 5 MB or less.");
        }
        String mime = sniff(bytes);
        if (mime == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_TYPE",
                    "Send the transfer photo as JPG, PNG or WebP.");
        }
        jdbc.update("UPDATE wallet_topups SET receipt_mime = ?, receipt_bytes = ?, receipt_at = CURRENT_TIMESTAMP "
                + "WHERE id = ?", mime, bytes, topUpId);
    }

    public Stored read(long topUpId) {
        List<Stored> rows = jdbc.query(
                "SELECT receipt_mime, receipt_bytes FROM wallet_topups WHERE id = ? AND receipt_bytes IS NOT NULL",
                (rs, i) -> new Stored(rs.getString("receipt_mime"), rs.getBytes("receipt_bytes")), topUpId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RECEIPT_NOT_FOUND", "No transfer photo on this request");
        }
        return rows.get(0);
    }

    /** The bytes decide the type, not the name the browser sent. */
    private static String sniff(byte[] b) {
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) return "image/jpeg";
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        return null;
    }
}
