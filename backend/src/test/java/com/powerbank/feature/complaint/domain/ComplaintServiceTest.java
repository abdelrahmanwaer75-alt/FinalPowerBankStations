package com.powerbank.feature.complaint.domain;

import com.powerbank.feature.returnflow.data.InspectionImage;
import com.powerbank.feature.returnflow.data.InspectionImageData;
import com.powerbank.feature.returnflow.data.InspectionImageDataRepository;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A complaint is the only thing a customer can send without an account, so the
 * parts that decide what staff sees later have to be right: the priority comes
 * from the measured numbers, those numbers reach the ticket, and the photos go
 * into the database rather than onto a disk a deploy replaces.
 */
class ComplaintServiceTest {

    private static final long STATION = 5L;
    private static final long REQUEST = 42L;

    private JdbcTemplate jdbc;
    private InspectionImageRepository images;
    private InspectionImageDataRepository blobs;
    private ComplaintService service;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        images = mock(InspectionImageRepository.class);
        blobs = mock(InspectionImageDataRepository.class);
        service = new ComplaintService(jdbc, images, blobs, "/tmp/powerbank-uploads");

        when(jdbc.queryForObject(contains("FROM stations WHERE id=?"), eq(Integer.class), eq(STATION)))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("WHERE reference=?"), eq(Long.class), anyString()))
                .thenReturn(REQUEST);
        when(jdbc.query(eq("SELECT name FROM stations WHERE id=?"), any(org.springframework.jdbc.core.ResultSetExtractor.class), eq(STATION)))
                .thenReturn("Station A");
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        InspectionImage saved = mock(InspectionImage.class);
        when(saved.getId()).thenReturn(7L);
        when(images.save(any(InspectionImage.class))).thenReturn(saved);
    }

    private static MultipartFile photo(String name) {
        // A real JPEG signature, because the service checks the bytes and not the type.
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0};
        return new MockMultipartFile("photo", name, "image/jpeg", bytes);
    }

    private ComplaintService.Form form(double percent, int regions, double largest) {
        return new ComplaintService.Form(STATION, null, "Nada", "0100", "cracked case",
                "Baseline 1", percent, regions, largest, 1400L);
    }

    @Test
    void thePriorityComesFromTheMeasuredNumbers() {
        var serious = service.create("10.0.0.1", null, form(3.40, 9, 1.20), List.of(photo("a.jpg")), List.of());
        assertEquals("HIGH", serious.priority());

        var quiet = service.create("10.0.0.2", null, form(0.10, 1, 0.02), List.of(photo("b.jpg")), List.of());
        assertEquals("LOW", quiet.priority());
    }

    @Test
    void theNumbersReachTheTicketAndTheDescription() {
        service.create("10.0.0.3", null, form(3.40, 9, 1.20), List.of(photo("a.jpg")), List.of());

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(1)).update(contains("crack_percent"), args.capture());
        Object[] values = args.getValue();
        // reference, station, unit, description, priority, user, then the six measured columns
        assertEquals(12, values.length, "the ticket carries the six measured columns");
        assertEquals(3.4, (Double) values[6], 0.001);
        assertEquals(9, values[7]);
        assertEquals(1.2, (Double) values[8], 0.001);
        assertEquals(1, values[9], "one photo in this complaint");
        assertEquals(1400L, values[10]);
        assertEquals("Baseline 1", values[11]);

        ArgumentCaptor<Object[]> anyInsert = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(1)).update(contains("issue_description"), anyInsert.capture());
        String description = (String) anyInsert.getValue()[3];
        assertTrue(description.contains("3.40%"), description);
        assertTrue(description.contains("أكبر منطقة"), description);
    }

    @Test
    void photosAreStoredInTheDatabaseNotOnDisk() {
        service.create("10.0.0.4", null, form(1.0, 2, 0.4),
                List.of(photo("a.jpg"), photo("b.jpg")), List.of(photo("overlay.jpg")));

        // Two customer photos and the marked overlay, each with its own bytes.
        verify(images, times(3)).save(any(InspectionImage.class));
        ArgumentCaptor<InspectionImageData> stored = ArgumentCaptor.forClass(InspectionImageData.class);
        verify(blobs, times(3)).save(stored.capture());
        assertTrue(stored.getAllValues().stream().allMatch(item -> item.getImageId() == 7L));
        assertTrue(stored.getAllValues().stream().allMatch(item -> item.getContent().length > 0));
    }

    @Test
    void aComplaintWithoutAMeasurementStillOpensATicket() {
        // A browser that could not run the check sends nothing; the ticket must still exist.
        var response = service.create("10.0.0.5", null,
                new ComplaintService.Form(STATION, null, "Nada", "0100", null, null, 0, 0, 0, 0),
                List.of(photo("a.jpg")), List.of());
        assertEquals("LOW", response.priority());
        assertEquals("CMP-", response.reference().substring(0, 4));
    }
}
