package com.example.svgmanager.service;

import com.example.svgmanager.dto.request.HeartbeatRequest;
import com.example.svgmanager.dto.response.HeartbeatResponse;
import com.example.svgmanager.dto.response.LoginSessionEventResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SessionSummaryV2Response;
import com.example.svgmanager.dto.response.UserDeviceResponse;
import com.example.svgmanager.dto.response.UserSessionDetailV2Response;

import java.time.LocalDateTime;

public interface SessionMonitoringService {

    SessionSummaryV2Response getSummary(Long dealerId);

    PageResponse<LoginSessionEventResponse> getLoginHistory(
            String q,
            String username,
            Long userId,
            Long dealerId,
            String clientType,
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size
    );

    byte[] exportLoginHistoryCsv(
            String q,
            String username,
            Long userId,
            Long dealerId,
            String clientType,
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to
    );

    UserSessionDetailV2Response getUserSessionDetail(Long userId);

    UserSessionDetailV2Response getMySessionDetail();

    UserDeviceResponse revokeMyDevice(Long deviceRegistrationId);

    HeartbeatResponse recordWebHeartbeat(HeartbeatRequest request, String clientIp);

    HeartbeatResponse recordInternalHeartbeat(HeartbeatRequest request, String clientIp);
}
