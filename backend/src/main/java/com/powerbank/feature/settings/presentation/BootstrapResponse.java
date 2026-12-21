package com.powerbank.feature.settings.presentation;
import com.powerbank.feature.customer.presentation.CustomerProfileResponse;

/**
 * Everything a page needs to know about the signed-in customer at startup, in one round trip:
 * the profile the header renders and the unread notification count it shows as a badge.
 */
public record BootstrapResponse(CustomerProfileResponse profile, long unreadCount) {}
