package com.powerbank.service;

import com.powerbank.dto.WaitingListResponse;
import com.powerbank.entity.Station;
import com.powerbank.entity.WaitingListEntry;
import com.powerbank.entity.WaitingListStatus;
import com.powerbank.repository.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class WaitingListServiceTest {

    @Test
    void mineLoadsQueuesOnceAndKeepsPositionsScopedToEachStation() {
        WaitingListRepository entries = mock(WaitingListRepository.class);
        StationRepository stations = mock(StationRepository.class);
        PowerBankRepository powerBanks = mock(PowerBankRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        WaitingListService service = new WaitingListService(entries, stations, powerBanks, users, notifications);

        Station firstStation = station(10L, "First");
        Station secondStation = station(20L, "Second");
        WaitingListEntry mineFirst = entry(101L, firstStation, WaitingListStatus.WAITING);
        WaitingListEntry mineNotified = entry(102L, firstStation, WaitingListStatus.NOTIFIED);
        WaitingListEntry mineSecond = entry(103L, secondStation, WaitingListStatus.WAITING);
        WaitingListEntry queueAhead = entry(99L, firstStation, WaitingListStatus.WAITING);

        when(entries.findByUserIdOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(mineFirst, mineNotified, mineSecond));
        when(entries.findByStationIdInAndStatusInOrderByCreatedAtAsc(anyCollection(), anyCollection()))
                .thenReturn(List.of(queueAhead, mineFirst, mineSecond));

        List<WaitingListResponse> response = service.mine(7L);

        assertEquals(java.util.Arrays.asList(2, null, 1), response.stream().map(WaitingListResponse::queuePosition).toList());
        assertEquals(List.of(10L, 10L, 20L), response.stream().map(WaitingListResponse::stationId).toList());
        verify(entries, times(1)).findByStationIdInAndStatusInOrderByCreatedAtAsc(anyCollection(), anyCollection());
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
        return entry;
    }
}
