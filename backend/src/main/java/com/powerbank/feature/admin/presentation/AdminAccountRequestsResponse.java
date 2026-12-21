package com.powerbank.feature.admin.presentation;

import java.util.List;

public record AdminAccountRequestsResponse(boolean canApprove, List<AdminAccountRequestRow> requests) { }
