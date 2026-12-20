package com.powerbank.service;

/** Behaviour of {@link AvatarService}, so collaborators depend on the contract and not the class. */
public interface IAvatarService {

    java.lang.String version(long p0);
    java.lang.String save(long p0, org.springframework.web.multipart.MultipartFile p1);
    com.powerbank.service.AvatarService.Stored read(long p0);
    void remove(long p0);
}
