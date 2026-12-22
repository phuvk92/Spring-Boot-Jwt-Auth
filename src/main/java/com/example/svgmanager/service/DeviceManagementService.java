package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.DeviceStatsResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SystemDeviceResponse;
import com.example.svgmanager.entity.Role;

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
        return getDevices(q, dealerId, null, status, null, null, page, size, sortBy, sortDir);
    }

    default PageResponse<SystemDeviceResponse> getDevices(
            String q,
            Long dealerId,
            String status,
            String presenceStatus,
            String sessionStatus,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        return getDevices(q, dealerId, null, status, presenceStatus, sessionStatus, page, size, sortBy, sortDir);
    }

    PageResponse<SystemDeviceResponse> getDevices(
            String q,
            Long dealerId,
            Role userRole,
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
