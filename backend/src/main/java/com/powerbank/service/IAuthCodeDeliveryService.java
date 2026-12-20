package com.powerbank.service;

/** Behaviour of {@link AuthCodeDeliveryService}, so collaborators depend on the contract and not the class. */
public interface IAuthCodeDeliveryService {

    void deliver(com.powerbank.entity.UserAccount p0, com.powerbank.entity.AuthTokenPurpose p1, java.lang.String p2);
    void deliverTo(java.lang.String p0, java.lang.String p1, java.lang.String p2, java.lang.String p3);
}
