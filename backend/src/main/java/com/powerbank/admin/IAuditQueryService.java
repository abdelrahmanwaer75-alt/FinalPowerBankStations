package com.powerbank.admin;

/** Behaviour of {@link AuditQueryService}, so collaborators depend on the contract and not the class. */
public interface IAuditQueryService {

    com.powerbank.dto.PageResponse<com.powerbank.dto.AuditLogResponse> list(java.lang.String p0, java.lang.String p1, java.lang.String p2, java.lang.String p3, int p4, int p5);
}
