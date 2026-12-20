package com.powerbank.service;

/** Behaviour of {@link ReturnImageService}, so collaborators depend on the contract and not the class. */
public interface IReturnImageService {

    java.util.List<com.powerbank.dto.ImageResponse> upload(long p0, long p1, java.util.List<org.springframework.web.multipart.MultipartFile> p2);
    com.powerbank.service.ReturnImageService.StoredImage readForStaff(long p0, long p1);
}
