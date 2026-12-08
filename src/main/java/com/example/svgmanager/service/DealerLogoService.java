package com.example.svgmanager.service;

import com.example.svgmanager.dto.internal.v2.InternalBrandingV2Response;
import com.example.svgmanager.dto.internal.v2.InternalDealerBrandingSummary;
import com.example.svgmanager.dto.response.DealerLogoEventResponse;
import com.example.svgmanager.dto.response.DealerLogoResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.entity.Dealer;
import org.springframework.web.multipart.MultipartFile;

public interface DealerLogoService {

    record DealerLogoBinary(
            Long dealerId,
            String dealerCode,
            byte[] bytes,
            String filename,
            String contentType,
            Long logoVersion,
            String etag
    ) {}

    // --- Dealer Self-Service (AGENT) ---
    DealerLogoResponse getMyDealerLogo();

    DealerLogoResponse uploadMyDealerLogo(MultipartFile file);

    DealerLogoResponse deleteMyDealerLogo();

    DealerLogoBinary loadMyDealerLogoFile();

    PageResponse<DealerLogoEventResponse> getMyDealerLogoHistory(int page, int size);

    // --- Admin Management (ADMIN) ---
    DealerLogoResponse getDealerLogo(Long dealerId);

    DealerLogoResponse uploadDealerLogo(Long dealerId, MultipartFile file);

    DealerLogoResponse deleteDealerLogo(Long dealerId);

    DealerLogoBinary loadDealerLogoFile(Long dealerId);

    PageResponse<DealerLogoEventResponse> getDealerLogoHistory(Long dealerId, String action, int page, int size);

    // --- Internal Cutting App V2 ---
    InternalBrandingV2Response getInternalBrandingForCurrentUser();

    DealerLogoBinary loadInternalBrandingLogoForCurrentUser();

    InternalDealerBrandingSummary buildDealerBrandingSummary(Dealer dealer);
}
