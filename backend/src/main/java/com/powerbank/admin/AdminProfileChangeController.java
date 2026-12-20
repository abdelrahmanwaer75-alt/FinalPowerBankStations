package com.powerbank.admin;

import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * A staff member changing their own name or email, and the owner deciding on the
 * changes that need their approval.
 */
@RestController
@RequestMapping("/api/admin/profile")
public class AdminProfileChangeController implements IAdminProfileChangeController {

    private final IAdminAccess access;
    private final IProfileChangeService changes;

    public AdminProfileChangeController(IAdminAccess access, IProfileChangeService changes) {
        this.access = access;
        this.changes = changes;
    }

    private long staff(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireStaff(id);
        return id;
    }

    /** My own requests, newest first. */
    @GetMapping("/changes")
    public List<Map<String, Object>> mine(Authentication auth) {
        return changes.mine(staff(auth));
    }

    @PostMapping("/email/start")
    public Map<String, Object> startEmail(Authentication auth, @RequestBody Map<String, String> body) {
        return changes.startEmailChange(staff(auth), body.get("email"));
    }

    @PostMapping("/email/verify")
    public Map<String, Object> verifyEmail(Authentication auth, @RequestBody Map<String, String> body) {
        return changes.verifyEmailChange(staff(auth), body.get("code"));
    }

    @PostMapping("/mobile")
    public Map<String, Object> mobile(Authentication auth, @RequestBody Map<String, String> body) {
        return changes.changeMobile(staff(auth), body.get("phone"));
    }

    /** Only the owner's own account: the service refuses anyone else. */
    @PostMapping("/role")
    public Map<String, Object> role(Authentication auth, @RequestBody Map<String, String> body) {
        return changes.changeRole(CurrentUser.id(auth), body.get("role"));
    }

    @PostMapping("/name")
    public Map<String, Object> name(Authentication auth, @RequestBody Map<String, String> body) {
        return changes.changeName(staff(auth), body.get("fullName"));
    }

    /** The owner's queue. */
    @GetMapping("/changes/pending")
    public List<Map<String, Object>> pending(Authentication auth) {
        return changes.pending(CurrentUser.id(auth));
    }

    @PostMapping("/changes/{id}/approve")
    public Map<String, Object> approve(Authentication auth, @PathVariable long id,
                                @RequestBody(required = false) Map<String, String> body) {
        return changes.decide(CurrentUser.id(auth), id, true, body == null ? null : body.get("note"));
    }

    @PostMapping("/changes/{id}/reject")
    public Map<String, Object> reject(Authentication auth, @PathVariable long id,
                               @RequestBody(required = false) Map<String, String> body) {
        return changes.decide(CurrentUser.id(auth), id, false, body == null ? null : body.get("note"));
    }
}
