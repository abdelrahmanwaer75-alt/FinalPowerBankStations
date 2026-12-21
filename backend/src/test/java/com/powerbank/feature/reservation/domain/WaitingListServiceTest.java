package com.powerbank.feature.reservation.domain;

import com.powerbank.feature.notification.domain.NotificationPort;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.StationRepository;
import com.powerbank.feature.station.data.PowerBankRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.feature.notification.domain.NotificationPort;
import com.powerbank.feature.reservation.data.WaitingListEntry;
import com.powerbank.feature.reservation.data.WaitingListRepository;
import com.powerbank.feature.reservation.data.WaitingListStatus;
import com.powerbank.feature.reservation.presentation.WaitingListResponse;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.feature.station.data.StationRepository;

class WaitingListServiceTest {

    @Test
    void mineLoadsQueuesOnceAndKeepsPositionsScopedToEachStation() {
        WaitingListRepository entries = mock(WaitingListRepository.class);
        StationRepository stations = mock(StationRepository.class);
        PowerBankRepository powerBanks = mock(PowerBankRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        NotificationPort notifications = mock(NotificationPort.class);
        WaitingListService service = new WaitingListService(entries, stations, powerBanks, users, notifications);

        Station firstStation = station(10L, "First");
        Station secondStation = station(20L, "Second");
        WaitingListEntry mineFirst = entry(101L, firstStation, WaitingListStatus.WAITING);
        WaitingListEntry mineNotified = entry(102L, firstStation, WaitingListStatus.NOTIFIED);
        WaitingListEntry mineSecond = entry(103L, secondStation, WaitingListStatus.WAITING);
        WaitingListEntry queueAhead = entry(99L, firstStation, WaitingListStatus.WAITING);

        when(entries.findByUserId(7L))
                .thenReturn(List.of(mineFirst, mineNotified, mineSecond));
        when(entries.findByStationIdInAndStatusIn(anyCollection(), anyCollection()))
                .thenReturn(List.of(queueAhead, mineFirst, mineSecond));

        List<WaitingListResponse> response = service.mine(7L);

        // The structure owns the order now: mine() is newest first, positions are oldest first.
        assertEquals(java.util.Arrays.asList(1, null, 2), response.stream().map(WaitingListResponse::queuePosition).toList());
        assertEquals(List.of(20L, 10L, 10L), response.stream().map(WaitingListResponse::stationId).toList());
        verify(entries, times(1)).findByStationIdInAndStatusIn(anyCollection(), anyCollection());
        verify(entries, never()).findByStationIdAndStatusInOrderByCreatedAtAsc(anyLong(), anyCollection());
    }

    private static Station station(Long id, String name) {
        Station station = mock(Station.class);
        when(station.getId()).thenReturn(id);
        when(station.getName()).thenReturn(name);
        when(station.getAddress()).thenReturn(name + " address");
        return station;
    }

    private static WaitingListEntry entry(Long id, Station station, WaitingListStatus status) {
        WaitingListEntry entry = mock(WaitingListEntry.class);
        when(entry.getId()).thenReturn(id);
        when(entry.getStation()).thenReturn(station);
        when(entry.getStatus()).thenReturn(status);
        when(entry.getCreatedAt()).thenReturn(java.time.Instant.ofEpochSecond(id));
        return entry;
    }
}
