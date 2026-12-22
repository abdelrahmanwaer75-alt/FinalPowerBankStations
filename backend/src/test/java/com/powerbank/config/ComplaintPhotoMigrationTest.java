package com.powerbank.config;

import com.powerbank.feature.returnflow.data.InspectionImageData;
import com.powerbank.feature.returnflow.data.InspectionImageDataRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Old complaint photos sit on a disk that a deploy replaces. The migration has
 * to move the ones that still exist, leave the row alone when the file is gone,
 * and never claim a photo it did not copy.
 */
class ComplaintPhotoMigrationTest {

    @Test
    void movesTheFilesThatStillExistAndNamesTheOnesThatDoNot(@TempDir Path root) throws Exception {
        Path dir = root.resolve("complaints").resolve("42");
        Files.createDirectories(dir);
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
        Files.write(dir.resolve("a.jpg"), bytes);

        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        InspectionImageDataRepository blobs = mock(InspectionImageDataRepository.class);
        ComplaintPhotoMigration migration =
                new ComplaintPhotoMigration(jdbc, blobs, root.toString());

        List<ComplaintPhotoMigration.Row> rows = List.of(
                new ComplaintPhotoMigration.Row(7L, "complaints/42/a.jpg"),
                new ComplaintPhotoMigration.Row(8L, "complaints/42/gone.jpg"));
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(rows);

        ComplaintPhotoMigration.Summary summary = migration.migrateAll();

        assertEquals(1, summary.migrated());
        assertEquals(1, summary.missing());
        assertEquals(0, summary.failed());

        ArgumentCaptor<InspectionImageData> saved = ArgumentCaptor.forClass(InspectionImageData.class);
        verify(blobs, times(1)).save(saved.capture());
        assertEquals(7L, saved.getValue().getImageId());
        assertArrayEquals(bytes, saved.getValue().getContent());
    }

    @Test
    void aMissingTableIsNotAFailure(@TempDir Path root) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenThrow(new IllegalStateException("no table"));
        ComplaintPhotoMigration migration =
                new ComplaintPhotoMigration(jdbc, mock(InspectionImageDataRepository.class), root.toString());

        ComplaintPhotoMigration.Summary summary = migration.migrateAll();

        assertEquals(0, summary.migrated());
        assertEquals(0, summary.missing());
    }

    @Test
    void aPathThatEscapesTheUploadFolderIsTreatedAsMissing(@TempDir Path root) throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        InspectionImageDataRepository blobs = mock(InspectionImageDataRepository.class);
        ComplaintPhotoMigration migration =
                new ComplaintPhotoMigration(jdbc, blobs, root.toString());
        when(jdbc.query(anyString(), any(RowMapper.class)))
                .thenReturn(List.of(new ComplaintPhotoMigration.Row(9L, "../../etc/passwd")));

        ComplaintPhotoMigration.Summary summary = migration.migrateAll();

        assertEquals(0, summary.migrated());
        assertEquals(1, summary.missing());
        verify(blobs, times(0)).save(any(InspectionImageData.class));
    }
}
