package com.powerbank.feature.complaint.domain;

import com.powerbank.config.CrackMeasureSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The numbers of an old complaint only exist in the text a person reads. The
 * backfill reads that text back into the columns, and leaves alone any ticket
 * whose text says nothing it can trust.
 */
class CrackNumberBackfillTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        CrackMeasureSchema.ready = true;
    }

    @AfterEach
    void tearDown() {
        CrackMeasureSchema.ready = false;
    }

    @Test
    void readsTheNumbersTheServiceWrites() {
        String text = "شكوى تلف من العميل عبر الموقع\nالتحليل في المتصفح: Baseline 1\n"
                + "نسبة التشققات: 2.34% — الأجسام المكتشفة: 5 — أكبر منطقة: 1.20%";
        assertEquals(2.34, CrackNumberBackfill.percentOf(text), 0.001);
        assertEquals(5, CrackNumberBackfill.regionsOf(text));
        assertEquals(1.2, CrackNumberBackfill.largestOf(text), 0.001);
    }

    @Test
    void anOlderDescriptionHasNoLargestRegion() {
        String text = "شكوى تلف من العميل عبر الموقع\nنسبة التشققات: 0.40% — الأجسام المكتشفة: 2";
        assertEquals(0.4, CrackNumberBackfill.percentOf(text), 0.001);
        assertEquals(2, CrackNumberBackfill.regionsOf(text));
        assertNull(CrackNumberBackfill.largestOf(text));
    }

    @Test
    void textWithoutNumbersIsNotGuessed() {
        assertNull(CrackNumberBackfill.percentOf("الجهاز وقع على الأرض"));
        assertNull(CrackNumberBackfill.percentOf(null));
        assertNull(CrackNumberBackfill.regionsOf(null));
        // A number outside 0..100 is not a percentage this app ever wrote.
        assertNull(CrackNumberBackfill.percentOf("نسبة التشققات: 240%"));
    }

    @Test
    void updatesOnlyTheTicketsItCanRead() {
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of(
                new CrackNumberBackfill.Row(11L, "CMP-AAAA", "نسبة التشققات: 3.40% — الأجسام المكتشفة: 9 — أكبر منطقة: 1.20%"),
                new CrackNumberBackfill.Row(12L, "CMP-BBBB", "نسبة التشققات: غير معروف")));

        CrackNumberBackfill.Summary summary = new CrackNumberBackfill(jdbc).run();

        assertEquals(1, summary.updated());
        assertEquals(1, summary.unreadable());

        ArgumentCaptor<Object> percent = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> regions = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> largest = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> id = ArgumentCaptor.forClass(Object.class);
        verify(jdbc).update(anyString(), percent.capture(), regions.capture(), largest.capture(), id.capture());
        assertEquals(3.4, (Double) percent.getValue(), 0.001);
        assertEquals(9, regions.getValue());
        assertEquals(1.2, (Double) largest.getValue(), 0.001);
        assertEquals(11L, id.getValue());
    }

    @Test
    void doesNothingWhenTheColumnsAreMissing() {
        CrackMeasureSchema.ready = false;
        CrackNumberBackfill.Summary summary = new CrackNumberBackfill(jdbc).run();
        assertEquals(0, summary.updated());
        verify(jdbc, org.mockito.Mockito.never()).update(anyString(), any(Object[].class));
    }
}
