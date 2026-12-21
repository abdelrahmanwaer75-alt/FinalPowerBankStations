package com.powerbank.feature.station.data;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "stations")
public class Station {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "total_capacity", nullable = false)
    private int totalCapacity;

    @Column(name = "opening_hours", length = 120)
    private String openingHours;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "name_ar", length = 120)
    private String nameAr;

    @Column(name = "name_en", length = 120)
    private String nameEn;

    @Column(name = "address_ar", length = 255)
    private String addressAr;

    @Column(name = "address_en", length = 255)
    private String addressEn;

    @Column(name = "city_ar", length = 100)
    private String cityAr;

    @Column(name = "city_en", length = 100)
    private String cityEn;

    @Column(name = "description_ar", columnDefinition = "TEXT")
    private String descriptionAr;

    @Column(name = "description_en", columnDefinition = "TEXT")
    private String descriptionEn;

    @Column(name = "image_path", length = 255)
    private String imagePath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StationStatus status = StationStatus.ACTIVE;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    protected Station() {}

    public Station(String name, String address, String city, BigDecimal latitude, BigDecimal longitude,
                   int totalCapacity, String openingHours, String contactPhone, String description) {
        apply(name, address, city, latitude, longitude, totalCapacity, openingHours, contactPhone, description);
    }

    public void apply(String name, String address, String city, BigDecimal latitude, BigDecimal longitude,
                      int totalCapacity, String openingHours, String contactPhone, String description) {
        this.name = name;
        this.address = address;
        this.city = city;
        this.latitude = latitude;
        this.longitude = longitude;
        this.totalCapacity = totalCapacity;
        this.openingHours = openingHours;
        this.contactPhone = contactPhone;
        this.description = description;
    }

    /**
     * The same place written in both languages. The plain columns keep the English
     * text (or the Arabic one when that is all there is) so anything that still
     * reads them shows something sensible.
     */
    public void applyLocalized(String nameAr, String nameEn, String addressAr, String addressEn,
                               String cityAr, String cityEn, String descriptionAr, String descriptionEn) {
        this.nameAr = trimToNull(nameAr);
        this.nameEn = trimToNull(nameEn);
        this.addressAr = trimToNull(addressAr);
        this.addressEn = trimToNull(addressEn);
        this.cityAr = trimToNull(cityAr);
        this.cityEn = trimToNull(cityEn);
        this.descriptionAr = trimToNull(descriptionAr);
        this.descriptionEn = trimToNull(descriptionEn);
        this.name = firstPresent(this.nameEn, this.nameAr, this.name);
        this.address = firstPresent(this.addressEn, this.addressAr, this.address);
        this.city = firstPresent(this.cityEn, this.cityAr, this.city);
        this.description = firstPresent(this.descriptionEn, this.descriptionAr, this.description);
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    public void setStatus(StationStatus status) { this.status = status; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public int getTotalCapacity() { return totalCapacity; }
    public String getOpeningHours() { return openingHours; }
    public String getContactPhone() { return contactPhone; }
    public String getDescription() { return description; }
    public String getNameAr() { return nameAr; }
    public String getNameEn() { return nameEn; }
    public String getAddressAr() { return addressAr; }
    public String getAddressEn() { return addressEn; }
    public String getCityAr() { return cityAr; }
    public String getCityEn() { return cityEn; }
    public String getDescriptionAr() { return descriptionAr; }
    public String getDescriptionEn() { return descriptionEn; }
    public String getImagePath() { return imagePath; }
    public StationStatus getStatus() { return status; }
    public Instant getUpdatedAt() { return updatedAt; }
}
