package com.powerbank.service;

/** Behaviour of {@link ComplaintService}, so collaborators depend on the contract and not the class. */
public interface IComplaintService {

    com.powerbank.dto.ComplaintResponse create(java.lang.String p0, java.lang.Long p1, com.powerbank.service.ComplaintService.Form p2, java.util.List<org.springframework.web.multipart.MultipartFile> p3, java.util.List<org.springframework.web.multipart.MultipartFile> p4);
    java.util.List<com.powerbank.dto.ImageResponse> listImages(long p0);
    com.powerbank.service.ComplaintService.StoredImage readImage(long p0, long p1);
}
