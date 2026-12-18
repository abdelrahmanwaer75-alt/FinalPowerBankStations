package com.powerbank.dto;

/**
 * Everything a page needs to know about the signed-in customer at startup, in one round trip:
 * the profile the header renders and the unread notification count it shows as a badge.
 */
public record BootstrapResponse(CustomerProfileResponse profile, long unreadCount) {}
