package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.DealerPlanV2Response;
import com.example.svgmanager.dto.response.DealerPortalLibraryV2Response;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response;
import com.example.svgmanager.dto.response.DealerPortalWorkersV2Response;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SystemDeviceResponse;

public interface DealerPortalV2Service {

    DealerPortalOverviewV2Response getOverview();

    DealerPortalReportV2Response getReport(String period);

    DealerPlanV2Response getPlan();

    DealerPortalWorkersV2Response getWorkers(
            String search,
            String status,
            Boolean enabled,
            String expirationStatus,
            int page,
            int size,
            String sortBy,
            String sortDirection
    );

    PageResponse<SystemDeviceResponse> getWorkshopDevices(String status, int page, int size);

    DealerPortalLibraryV2Response getLibrary(String search, int page, int size);
}
