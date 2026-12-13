package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.CutHistoryStatsV2Response;
import com.example.svgmanager.dto.response.CutJobV2Response;
import com.example.svgmanager.dto.response.PageResponse;

import java.time.LocalDateTime;

public interface CutHistoryV2Service {

    PageResponse<CutJobV2Response> getCutHistory(
            Long requestedDealerId,
            Long userId,
            String username,
            String outcome,
            String status,
            String keyword,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size,
            String sortBy,
            String sortDirection
    );

    CutHistoryStatsV2Response getCutHistoryStats(
            Long requestedDealerId,
            Long userId,
            String username,
            String outcome,
            String status,
            String keyword,
            LocalDateTime from,
            LocalDateTime to
    );

    CutJobV2Response getCutJobDetail(Long id);

    byte[] exportCutHistoryCsv(
            Long requestedDealerId,
            Long userId,
            String username,
            String outcome,
            String status,
            String keyword,
            LocalDateTime from,
            LocalDateTime to
    );
}
