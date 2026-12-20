package com.powerbank.admin;

import java.util.List;
import java.util.Map;

/** The owner's side: what is waiting, and the decision. */
public interface IProfileChangeApprovals {

    List<Map<String, Object>> pending(long actorId);

    Map<String, Object> decide(long actorId, long id, boolean approve, String note);
}
