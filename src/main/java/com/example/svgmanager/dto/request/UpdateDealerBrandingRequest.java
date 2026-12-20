package com.example.svgmanager.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Cập nhật cấu hình nhận diện riêng của đại lý")
public class UpdateDealerBrandingRequest {

    @Size(max = 255, message = "Tên hiển thị tối đa 255 ký tự")
    private String displayName;

    @Size(max = 255, message = "Khẩu hiệu tối đa 255 ký tự")
    private String slogan;

    @Size(max = 50, message = "Hotline tối đa 50 ký tự")
    private String hotline;

    @Size(max = 7, message = "Mã màu chủ đạo không hợp lệ")
    private String primaryColor;

    @Size(max = 7, message = "Mã màu phụ không hợp lệ")
    private String secondaryColor;

    @Size(max = 10, message = "Giao diện tối đa 10 ký tự")
    private String theme;

    private Boolean allowWorkerThemeToggle;

    private Boolean showDealerNameNextToLogo;

    private Boolean protectScreenCapture;

    @Size(max = 500, message = "Thông tin in phiếu giao xe tối đa 500 ký tự")
    private String receiptFooter;

    private Boolean printLogoOnReceipt;

    private Boolean watermarkPdf;

    public UpdateDealerBrandingRequest() {
    }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getSlogan() { return slogan; }
    public void setSlogan(String slogan) { this.slogan = slogan; }
    public String getHotline() { return hotline; }
    public void setHotline(String hotline) { this.hotline = hotline; }
    public String getPrimaryColor() { return primaryColor; }
    public void setPrimaryColor(String primaryColor) { this.primaryColor = primaryColor; }
    public String getSecondaryColor() { return secondaryColor; }
    public void setSecondaryColor(String secondaryColor) { this.secondaryColor = secondaryColor; }
    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = theme; }
    public Boolean getAllowWorkerThemeToggle() { return allowWorkerThemeToggle; }
    public void setAllowWorkerThemeToggle(Boolean allowWorkerThemeToggle) { this.allowWorkerThemeToggle = allowWorkerThemeToggle; }
    public Boolean getShowDealerNameNextToLogo() { return showDealerNameNextToLogo; }
    public void setShowDealerNameNextToLogo(Boolean showDealerNameNextToLogo) { this.showDealerNameNextToLogo = showDealerNameNextToLogo; }
    public Boolean getProtectScreenCapture() { return protectScreenCapture; }
    public void setProtectScreenCapture(Boolean protectScreenCapture) { this.protectScreenCapture = protectScreenCapture; }
    public String getReceiptFooter() { return receiptFooter; }
    public void setReceiptFooter(String receiptFooter) { this.receiptFooter = receiptFooter; }
    public Boolean getPrintLogoOnReceipt() { return printLogoOnReceipt; }
    public void setPrintLogoOnReceipt(Boolean printLogoOnReceipt) { this.printLogoOnReceipt = printLogoOnReceipt; }
    public Boolean getWatermarkPdf() { return watermarkPdf; }
    public void setWatermarkPdf(Boolean watermarkPdf) { this.watermarkPdf = watermarkPdf; }
}
