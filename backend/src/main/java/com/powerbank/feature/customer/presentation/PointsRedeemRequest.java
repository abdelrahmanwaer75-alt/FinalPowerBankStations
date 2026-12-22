package com.powerbank.feature.customer.presentation;

/**
 * How many points the customer wants to turn into wallet balance. The server checks the number
 * against what they can still redeem, so a stale page cannot spend points twice.
 */
public record PointsRedeemRequest(Integer points) {}
