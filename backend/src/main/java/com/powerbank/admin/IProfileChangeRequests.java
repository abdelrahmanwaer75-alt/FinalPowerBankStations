package com.powerbank.admin;

import java.util.List;
import java.util.Map;

/** The staff member's side of a profile change. */
public interface IProfileChangeRequests {

    List<Map<String, Object>> mine(long userId);

    Map<String, Object> startEmailChange(long userId, String rawEmail);

    Map<String, Object> verifyEmailChange(long userId, String code);

    Map<String, Object> changeName(long userId, String rawName);

    Map<String, Object> changeMobile(long userId, String rawPhone);

    Map<String, Object> changeRole(long userId, String rawRole);
}
