package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.DeviceStatsResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SystemDeviceResponse;

/**
 * Nghiệp vụ danh sách và thống kê thiết bị toàn hệ thống (F-57 · NGO-422).
 */
public interface DeviceManagementService {

    default PageResponse<SystemDeviceResponse> getDevices(
            String q,
            Long dealerId,
            String status,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        return getDevices(q, dealerId, status, null, null, page, size, sortBy, sortDir);
    }

    PageResponse<SystemDeviceResponse> getDevices(
            String q,
            Long dealerId,
            String status,
            String presenceStatus,
            String sessionStatus,
            int page,
            int size,
            String sortBy,
            String sortDir
    );

    DeviceStatsResponse getStats();
}
