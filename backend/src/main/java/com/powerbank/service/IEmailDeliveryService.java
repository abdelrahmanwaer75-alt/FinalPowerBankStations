package com.powerbank.service;

/** Behaviour of {@link EmailDeliveryService}, so collaborators depend on the contract and not the class. */
public interface IEmailDeliveryService {

    void send(java.lang.String p0, java.lang.String p1, java.lang.String p2, java.lang.String p3);
    void send(java.lang.String p0, java.lang.String p1, java.lang.String p2, java.lang.String p3, java.lang.String p4);
}
