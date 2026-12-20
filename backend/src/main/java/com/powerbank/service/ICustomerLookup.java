package com.powerbank.service;

/** Behaviour of {@link CustomerLookup}, so collaborators depend on the contract and not the class. */
public interface ICustomerLookup {

    java.util.Optional<com.powerbank.entity.UserAccount> findUser(java.lang.String p0);
    java.util.Optional<com.powerbank.entity.UserAccount> customerWithEmail(java.lang.String p0);
    com.powerbank.entity.UserAccount userFor(java.lang.String p0);
}
