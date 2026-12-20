package com.powerbank.admin;

/** Behaviour of {@link AuditService}, so collaborators depend on the contract and not the class. */
public interface IAuditService {

    void success(long p0, java.lang.String p1, java.lang.String p2, java.lang.Object p3, java.lang.String p4);
}
