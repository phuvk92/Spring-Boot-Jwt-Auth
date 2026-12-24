package com.example.svgmanager.dto.response;

import com.example.svgmanager.entity.CutJob;
import com.example.svgmanager.entity.CutOutcome;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO lịch sử cắt V2 cho Admin & Dealer Portal.
 * Giữ nguyên ràng buộc F-38: tuyệt đối không chứa trường hình học hay tọa độ thiết kế.
 */
@Schema(description = "Bản ghi lịch sử cắt V2 (Admin / Đại lý)")
public class CutJobV2Response {

    @Schema(description = "ID lệnh cắt", example = "1024")
    private Long id;

    @Schema(description = "Thời điểm cắt (server LocalDateTime)")
    private LocalDateTime cutAt;

    @Schema(description = "Thời điểm tạo bản ghi")
    private LocalDateTime createdAt;

    @Schema(description = "Nhãn mẫu xe", example = "Kia Sorento")
    private String vehicleLabel;

    @Schema(description = "Nhãn chi tiết đã cắt", example = "Đèn hậu")
    private String partLabel;

    @Schema(description = "Nhãn tiêu hao phim nguyên văn", example = "0,9 m")
    private String filmUsage;

    @Schema(description = "Số đo tiêu hao phim theo mét")
    private BigDecimal filmUsageMeters;

    @Schema(description = "Thời lượng cắt nguyên văn", example = "2′ 18″")
    private String duration;

    @Schema(description = "Kết quả cắt (COMPLETED / RECUT / MISALIGNED)")
    private String outcome;

    @Schema(description = "Trạng thái nghiệp vụ lượt cắt (SUCCESS / REFUNDED)")
    private String status;

    @Schema(description = "Số lượt cắt đã trừ")
    private Integer cutsConsumed;

    @Schema(description = "Số dư quota trước khi cắt")
    private Integer balanceBefore;

    @Schema(description = "Số dư quota sau khi cắt")
    private Integer balanceAfter;

    @Schema(description = "User ID thợ thực hiện")
    private Long userId;

    @Schema(description = "Username thợ thực hiện")
    private String username;

    @Schema(description = "Họ tên thợ thực hiện")
    private String userFullName;

    @Schema(description = "Dealer ID đại lý")
    private Long dealerId;

    @Schema(description = "Tên đại lý")
    private String dealerName;

    @Schema(description = "Device ID nội bộ")
    private Long deviceId;

    @Schema(description = "Tên thiết bị cắt")
    private String deviceName;

    @Schema(description = "Mã thiết kế đã cắt")
    private String designId;

    @Schema(description = "Phiên bản thiết kế")
    private Integer designVersion;

    @Schema(description = "Thiết kế còn liên kết khả dụng hay không")
    private boolean designAvailable;

    @Schema(description = "Request / Correlation ID")
    private String requestId;

    public CutJobV2Response() {
    }

    public static CutJobV2Response fromEntity(CutJob job) {
        CutJobV2Response dto = new CutJobV2Response();
        dto.setId(job.getId());
        dto.setCutAt(job.getCutAt());
        dto.setCreatedAt(job.getCreatedAt());
        dto.setVehicleLabel(job.getVehicleLabel());
        dto.setPartLabel(job.getPartLabel());
        dto.setFilmUsage(job.getFilmUsage());
        dto.setFilmUsageMeters(job.getFilmUsageMeters());
        dto.setDuration(job.getDuration());
        CutOutcome outcomeEnum = job.getOutcome();
        dto.setOutcome(outcomeEnum != null ? outcomeEnum.name() : CutOutcome.COMPLETED.name());
        dto.setStatus(job.getStatus() != null ? job.getStatus() : "SUCCESS");
        dto.setCutsConsumed(job.getCutsConsumed() != null ? job.getCutsConsumed() : 1);
        dto.setBalanceBefore(job.getBalanceBefore());
        dto.setBalanceAfter(job.getBalanceAfter());
        if (job.getUser() != null) {
            dto.setUserId(job.getUser().getId());
            dto.setUserFullName(job.getUser().getFullName());
        }
        String resolvedUsername = job.getUsername();
        if ((resolvedUsername == null || resolvedUsername.isBlank()) && job.getUser() != null) {
            resolvedUsername = job.getUser().getUsername();
        }
        dto.setUsername(resolvedUsername);

        if (job.getDealer() != null) {
            dto.setDealerId(job.getDealer().getId());
        }
        String resolvedDealerName = job.getDealerName();
        if ((resolvedDealerName == null || resolvedDealerName.isBlank()) && job.getDealer() != null) {
            resolvedDealerName = job.getDealer().getName();
        }
        dto.setDealerName(resolvedDealerName);

        if (job.getUserDevice() != null) {
            dto.setDeviceId(job.getUserDevice().getId());
            dto.setDeviceName(job.getUserDevice().getDeviceName());
        }
        dto.setDesignId(job.getDesignId());
        dto.setDesignVersion(job.getDesignVersion());
        dto.setDesignAvailable(job.getDesignId() != null && !job.getDesignId().isBlank());
        dto.setRequestId(job.getRequestId());
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public LocalDateTime getCutAt() { return cutAt; }
    public void setCutAt(LocalDateTime cutAt) { this.cutAt = cutAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getVehicleLabel() { return vehicleLabel; }
    public void setVehicleLabel(String vehicleLabel) { this.vehicleLabel = vehicleLabel; }
    public String getPartLabel() { return partLabel; }
    public void setPartLabel(String partLabel) { this.partLabel = partLabel; }
    public String getFilmUsage() { return filmUsage; }
    public void setFilmUsage(String filmUsage) { this.filmUsage = filmUsage; }
    public BigDecimal getFilmUsageMeters() { return filmUsageMeters; }
    public void setFilmUsageMeters(BigDecimal filmUsageMeters) { this.filmUsageMeters = filmUsageMeters; }
    public String getDuration() { return duration; }
    public void setDuration(String duration) { this.duration = duration; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getCutsConsumed() { return cutsConsumed; }
    public void setCutsConsumed(Integer cutsConsumed) { this.cutsConsumed = cutsConsumed; }
    public Integer getBalanceBefore() { return balanceBefore; }
    public void setBalanceBefore(Integer balanceBefore) { this.balanceBefore = balanceBefore; }
    public Integer getBalanceAfter() { return balanceAfter; }
    public void setBalanceAfter(Integer balanceAfter) { this.balanceAfter = balanceAfter; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getUserFullName() { return userFullName; }
    public void setUserFullName(String userFullName) { this.userFullName = userFullName; }
    public Long getDealerId() { return dealerId; }
    public void setDealerId(Long dealerId) { this.dealerId = dealerId; }
    public String getDealerName() { return dealerName; }
    public void setDealerName(String dealerName) { this.dealerName = dealerName; }
    public Long getDeviceId() { return deviceId; }
    public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getDesignId() { return designId; }
    public void setDesignId(String designId) { this.designId = designId; }
    public Integer getDesignVersion() { return designVersion; }
    public void setDesignVersion(Integer designVersion) { this.designVersion = designVersion; }
    public boolean isDesignAvailable() { return designAvailable; }
    public void setDesignAvailable(boolean designAvailable) { this.designAvailable = designAvailable; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
}
