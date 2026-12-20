package com.powerbank.admin;

/** Behaviour of {@link ReturnReviewService}, so collaborators depend on the contract and not the class. */
public interface IReturnReviewService {

    java.util.List<com.powerbank.dto.AdminReturnRow> queue(com.powerbank.entity.ReturnStatus p0);
    void approve(long p0, long p1, java.lang.String p2);
    void reject(long p0, long p1, java.lang.String p2);
    void requestManualReview(long p0, long p1, java.lang.String p2);
}
