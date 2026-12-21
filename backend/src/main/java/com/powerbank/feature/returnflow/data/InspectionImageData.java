package com.powerbank.feature.returnflow.data;

import jakarta.persistence.*;

/**
 * The photo itself. It is kept in the database, not on the container disk, so a
 * redeploy cannot lose a return photo while its row survives.
 */
@Entity
@Table(name = "inspection_image_data")
public class InspectionImageData {

    @Id
    @Column(name = "image_id", nullable = false)
    private Long imageId;

    @Lob
    @Column(name = "content", nullable = false)
    private byte[] content;

    protected InspectionImageData() {}

    public InspectionImageData(Long imageId, byte[] content) {
        this.imageId = imageId;
        this.content = content;
    }

    public Long getImageId() { return imageId; }
    public byte[] getContent() { return content; }
}
