package com.powerbank.service;

import com.powerbank.dto.ImageResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** The photos a complaint carries. */
public interface IComplaintPhotos {

    byte[] validate(MultipartFile file);

    void save(long requestId, byte[] bytes, String baseName, Long userId);

    List<ImageResponse> list(long requestId);

    ComplaintService.StoredImage read(long requestId, long imageId);
}
