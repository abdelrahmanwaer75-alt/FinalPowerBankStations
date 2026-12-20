package com.powerbank.admin;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.dto.PowerBankStatusEventResponse;
import com.powerbank.entity.PowerBankStatusEvent;
import com.powerbank.repository.PowerBankStatusEventRepository;

import datastructure.linkedlist.StatusHistoryList;
import datastructure.models.StatusHistory;

@Service
@Transactional(readOnly = true)
public class PowerBankStatusHistoryService {
    private final PowerBankStatusEventRepository events;

    public PowerBankStatusHistoryService(PowerBankStatusEventRepository events) {
        this.events = events;
    }

    /** Newest first through the stack: push ascending, pop descending. */
    private static StatusHistory[] newestFirst(StatusHistory[] ascending) {
        datastructure.stack.ArrayStack<StatusHistory> stack =
                new datastructure.stack.ArrayStack<>(Math.max(1, ascending.length));
        for (StatusHistory item : ascending) stack.push(item);
        StatusHistory[] out = new StatusHistory[ascending.length];
        for (int i = 0; i < out.length; i++) out[i] = stack.pop();
        return out;
    }

    public List<PowerBankStatusEventResponse> list(Long powerBankId) {
        // One row is written for every unit that is created, so the all-devices view reads
        // the newest two hundred rather than the whole table: loading all of it took the
        // endpoint past a minute and never returned.
        List<PowerBankStatusEvent> rows = powerBankId == null
                ? events.findTop200ByOrderByChangedAtDescIdDesc()
                : events.findByPowerBankId(powerBankId);
        StatusHistoryList history = new StatusHistoryList();
        for (PowerBankStatusEvent row : rows) {
            history.insert(new StatusHistory(row.getId(), row.getPowerBankId(), row.getOldStatus(),
                    row.getNewStatus(), row.getChangedAt().toString()));
        }
        StatusHistory[] selected = powerBankId == null ? history.toArray() : history.searchByPowerBankId(powerBankId);
        // The all-devices view stays newest first, as it was before the list owned the order.
        // The list keeps ascending order and the service reverses at the boundary.
        if (powerBankId == null) selected = newestFirst(selected);
        return java.util.Arrays.stream(selected).map(item -> new PowerBankStatusEventResponse(
                item.getEventId(), item.getPowerBankId(), item.getOldStatus(), item.getNewStatus(),
                java.time.Instant.parse(item.getChangeDate()))).toList();
    }
}
