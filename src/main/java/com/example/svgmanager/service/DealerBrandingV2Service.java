package com.example.svgmanager.service;

import com.example.svgmanager.dto.request.UpdateDealerBrandingRequest;
import com.example.svgmanager.dto.response.DealerBrandingV2Response;
import org.springframework.web.multipart.MultipartFile;

public interface DealerBrandingV2Service {

    record BrandingAssetBinary(
            byte[] bytes,
            String contentType,
            String filename
    ) {
    }

    DealerBrandingV2Response getMyBranding();

    DealerBrandingV2Response updateMyBranding(UpdateDealerBrandingRequest request);

    DealerBrandingV2Response resetMyBranding();

    DealerBrandingV2Response uploadMyAsset(String slot, MultipartFile file);

    DealerBrandingV2Response deleteMyAsset(String slot);

    BrandingAssetBinary loadMyAsset(String slot);
}
