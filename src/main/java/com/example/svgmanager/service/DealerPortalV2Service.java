package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.DealerPlanV2Response;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response;

public interface DealerPortalV2Service {

    DealerPortalOverviewV2Response getOverview();

    DealerPortalReportV2Response getReport(String period);

    DealerPlanV2Response getPlan();
}
