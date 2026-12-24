package com.example.svgmanager.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Thống kê tổng hợp lịch sử cắt V2 theo phạm vi truy cập và bộ lọc")
public class CutHistoryStatsV2Response {

    @Schema(description = "Tổng số lệnh cắt")
    private long totalJobs;

    @Schema(description = "Số lệnh hoàn tất (COMPLETED)")
    private long completedJobs;

    @Schema(description = "Số lệnh cắt lại (RECUT)")
    private long recutJobs;

    @Schema(description = "Số lệnh lệch dao / lỗi (MISALIGNED)")
    private long misalignedJobs;

    @Schema(description = "Tổng số job cần lưu ý/lỗi (RECUT + MISALIGNED)")
    private long errorJobs;

    @Schema(description = "Tổng số mét phim tiêu thụ (null nếu chưa có dữ liệu đo dạng số)")
    private BigDecimal totalFilmMeters;

    @Schema(description = "Chuỗi hiển thị tổng phim đã dùng (null nếu chưa có số liệu đo)")
    private String filmUsedDisplay;

    @Schema(description = "Số mẫu xe khác nhau")
    private long uniqueVehicles;

    @Schema(description = "Số thợ khác nhau có phát sinh job")
    private long uniqueWorkers;

    @Schema(description = "Tổng số lượt cắt đã trừ")
    private long totalCutsConsumed;

    @Schema(description = "Danh sách username thợ trong phạm vi để phục vụ lọc")
    private List<String> workers;

    @Schema(description = "Danh sách thợ kèm họ tên để hiển thị bộ lọc")
    private List<WorkerOption> workerOptions;

    public CutHistoryStatsV2Response() {
    }

    public CutHistoryStatsV2Response(
            long totalJobs,
            long completedJobs,
            long recutJobs,
            long misalignedJobs,
            long errorJobs,
            BigDecimal totalFilmMeters,
            String filmUsedDisplay,
            long uniqueVehicles,
            long uniqueWorkers,
            long totalCutsConsumed,
            List<String> workers
    ) {
        this.totalJobs = totalJobs;
        this.completedJobs = completedJobs;
        this.recutJobs = recutJobs;
        this.misalignedJobs = misalignedJobs;
        this.errorJobs = errorJobs;
        this.totalFilmMeters = totalFilmMeters;
        this.filmUsedDisplay = filmUsedDisplay;
        this.uniqueVehicles = uniqueVehicles;
        this.uniqueWorkers = uniqueWorkers;
        this.totalCutsConsumed = totalCutsConsumed;
        this.workers = workers;
    }

    public long getTotalJobs() { return totalJobs; }
    public void setTotalJobs(long totalJobs) { this.totalJobs = totalJobs; }
    public long getCompletedJobs() { return completedJobs; }
    public void setCompletedJobs(long completedJobs) { this.completedJobs = completedJobs; }
    public long getRecutJobs() { return recutJobs; }
    public void setRecutJobs(long recutJobs) { this.recutJobs = recutJobs; }
    public long getMisalignedJobs() { return misalignedJobs; }
    public void setMisalignedJobs(long misalignedJobs) { this.misalignedJobs = misalignedJobs; }
    public long getErrorJobs() { return errorJobs; }
    public void setErrorJobs(long errorJobs) { this.errorJobs = errorJobs; }
    public BigDecimal getTotalFilmMeters() { return totalFilmMeters; }
    public void setTotalFilmMeters(BigDecimal totalFilmMeters) { this.totalFilmMeters = totalFilmMeters; }
    public String getFilmUsedDisplay() { return filmUsedDisplay; }
    public void setFilmUsedDisplay(String filmUsedDisplay) { this.filmUsedDisplay = filmUsedDisplay; }
    public long getUniqueVehicles() { return uniqueVehicles; }
    public void setUniqueVehicles(long uniqueVehicles) { this.uniqueVehicles = uniqueVehicles; }
    public long getUniqueWorkers() { return uniqueWorkers; }
    public void setUniqueWorkers(long uniqueWorkers) { this.uniqueWorkers = uniqueWorkers; }
    public long getTotalCutsConsumed() { return totalCutsConsumed; }
    public void setTotalCutsConsumed(long totalCutsConsumed) { this.totalCutsConsumed = totalCutsConsumed; }
    public List<String> getWorkers() { return workers; }
    public void setWorkers(List<String> workers) { this.workers = workers; }
    public List<WorkerOption> getWorkerOptions() { return workerOptions; }
    public void setWorkerOptions(List<WorkerOption> workerOptions) { this.workerOptions = workerOptions; }

    public record WorkerOption(String username, String fullName) {
    }
}
