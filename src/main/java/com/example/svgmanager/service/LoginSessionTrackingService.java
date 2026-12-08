package com.example.svgmanager.service;

import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;

public interface LoginSessionTrackingService {

    void recordLoginSuccess(
            User user,
            String clientType,
            String clientVersion,
            String deviceId,
            Long deviceRegId,
            String deviceName,
            String sessionId,
            String ipAddress,
            String details
    );

    void recordLoginFailure(
            User user,
            String usernameAttempted,
            String clientType,
            String clientVersion,
            String deviceId,
            String ipAddress,
            String eventType,
            String errorCode,
            String details
    );

    void recordLogout(
            User user,
            String username,
            String role,
            String clientType,
            String clientVersion,
            String deviceId,
            Long deviceRegId,
            String deviceName,
            String sessionId,
            String ipAddress,
            String details
    );

    void recordDeviceEvent(
            User user,
            UserDevice device,
            String eventType,
            String result,
            String errorCode,
            String ipAddress,
            String details
    );

    boolean touchUserHeartbeat(User user, String clientType, String ipAddress);

    boolean touchDeviceHeartbeat(User user, UserDevice device, String clientVersion, String ipAddress);
}
