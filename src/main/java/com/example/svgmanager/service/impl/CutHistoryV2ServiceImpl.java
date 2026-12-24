package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.response.CutHistoryStatsV2Response;
import com.example.svgmanager.dto.response.CutJobV2Response;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.entity.CutJob;
import com.example.svgmanager.entity.CutOutcome;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.ResourceNotFoundException;
import com.example.svgmanager.repository.CutJobRepository;
import com.example.svgmanager.repository.CutJobSpecification;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.CutHistoryV2Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
public class CutHistoryV2ServiceImpl implements CutHistoryV2Service {

    private static final DateTimeFormatter CSV_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "cutAt", "createdAt", "vehicleLabel", "partLabel", "username", "outcome", "filmUsageMeters", "cutsConsumed"
    );

    private final CutJobRepository cutJobRepository;
    private final DealerRepository dealerRepository;
    private final CurrentUserService currentUserService;

    public CutHistoryV2ServiceImpl(
            CutJobRepository cutJobRepository,
            DealerRepository dealerRepository,
            CurrentUserService currentUserService
    ) {
        this.cutJobRepository = cutJobRepository;
        this.dealerRepository = dealerRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CutJobV2Response> getCutHistory(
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
    ) {
        ScopeContext scope = resolveScope(requestedDealerId);
        Specification<CutJob> spec = CutJobSpecification.filter(
                scope.effectiveDealerId(), userId, username, outcome, status, keyword, from, to
        );

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        String resolvedSortField = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy)) ? sortBy : "cutAt";
        Sort.Direction direction = "ASC".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(direction, resolvedSortField).and(Sort.by(Sort.Direction.DESC, "id"))
        );

        Page<CutJobV2Response> result = cutJobRepository.findAll(spec, pageable).map(CutJobV2Response::fromEntity);
        return PageResponse.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public CutHistoryStatsV2Response getCutHistoryStats(
            Long requestedDealerId,
            Long userId,
            String username,
            String outcome,
            String status,
            String keyword,
            LocalDateTime from,
            LocalDateTime to
    ) {
        ScopeContext scope = resolveScope(requestedDealerId);
        Specification<CutJob> spec = CutJobSpecification.filter(
                scope.effectiveDealerId(), userId, username, outcome, status, keyword, from, to
        );

        List<CutJob> rows = cutJobRepository.findAll(spec);

        long totalJobs = rows.size();
        long completedJobs = 0;
        long recutJobs = 0;
        long misalignedJobs = 0;
        long totalCutsConsumed = 0;

        BigDecimal totalMeters = BigDecimal.ZERO;
        boolean hasMeters = false;

        Set<String> vehicles = new LinkedHashSet<>();
        Set<String> workers = new LinkedHashSet<>();
        java.util.Map<String, String> workerFullNames = new java.util.LinkedHashMap<>();

        for (CutJob row : rows) {
            CutOutcome o = row.getOutcome() != null ? row.getOutcome() : CutOutcome.COMPLETED;
            if (o == CutOutcome.COMPLETED) {
                completedJobs++;
            } else if (o == CutOutcome.RECUT) {
                recutJobs++;
            } else if (o == CutOutcome.MISALIGNED) {
                misalignedJobs++;
            }

            if (row.getFilmUsageMeters() != null) {
                hasMeters = true;
                totalMeters = totalMeters.add(row.getFilmUsageMeters());
            }

            if (StringUtils.hasText(row.getVehicleLabel())) {
                vehicles.add(row.getVehicleLabel().trim().toLowerCase(Locale.ROOT));
            }

            String workerName = row.getUsername();
            if (!StringUtils.hasText(workerName) && row.getUser() != null) {
                workerName = row.getUser().getUsername();
            }
            if (StringUtils.hasText(workerName)) {
                String cleanUname = workerName.trim();
                workers.add(cleanUname);
                String fullName = row.getUser() != null && StringUtils.hasText(row.getUser().getFullName())
                        ? row.getUser().getFullName().trim()
                        : null;
                workerFullNames.putIfAbsent(cleanUname, fullName != null ? fullName : cleanUname);
            }

            totalCutsConsumed += row.getCutsConsumed() != null ? row.getCutsConsumed() : 1;
        }

        BigDecimal effectiveMeters = hasMeters ? totalMeters : null;
        String filmUsedDisplay = hasMeters
                ? totalMeters.stripTrailingZeros().toPlainString().replace('.', ',') + " m"
                : null;

        List<String> sortedWorkers = workers.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        List<CutHistoryStatsV2Response.WorkerOption> workerOptions = sortedWorkers.stream()
                .map(u -> new CutHistoryStatsV2Response.WorkerOption(u, workerFullNames.getOrDefault(u, u)))
                .toList();

        CutHistoryStatsV2Response statsResponse = new CutHistoryStatsV2Response(
                totalJobs,
                completedJobs,
                recutJobs,
                misalignedJobs,
                recutJobs + misalignedJobs,
                effectiveMeters,
                filmUsedDisplay,
                vehicles.size(),
                workers.size(),
                totalCutsConsumed,
                sortedWorkers
        );
        statsResponse.setWorkerOptions(workerOptions);
        return statsResponse;
    }

    @Override
    @Transactional(readOnly = true)
    public CutJobV2Response getCutJobDetail(Long id) {
        ScopeContext scope = resolveScope(null);
        CutJob job = cutJobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lệnh cắt #" + id, "CUT_JOB_NOT_FOUND"));

        if (!scope.isAdmin()) {
            Long jobDealerId = job.getDealer() != null ? job.getDealer().getId()
                    : (job.getUser() != null && job.getUser().getDealer() != null ? job.getUser().getDealer().getId() : null);
            if (!Objects.equals(jobDealerId, scope.effectiveDealerId())) {
                throw new ForbiddenException("Bạn không có quyền xem lệnh cắt của đại lý khác.", ErrorCodes.FORBIDDEN);
            }
        }

        return CutJobV2Response.fromEntity(job);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportCutHistoryCsv(
            Long requestedDealerId,
            Long userId,
            String username,
            String outcome,
            String status,
            String keyword,
            LocalDateTime from,
            LocalDateTime to
    ) {
        ScopeContext scope = resolveScope(requestedDealerId);
        Specification<CutJob> spec = CutJobSpecification.filter(
                scope.effectiveDealerId(), userId, username, outcome, status, keyword, from, to
        );

        List<CutJob> rows = cutJobRepository.findAll(
                spec,
                Sort.by(Sort.Direction.DESC, "cutAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("Job ID,Thời gian cắt,Mẫu xe,Chi tiết,Thợ");
        if (scope.isAdmin()) {
            sb.append(",Đại lý");
        }
        sb.append(",Thiết bị,Phim,Phim (m),Thời lượng,Kết quả,Trạng thái,Lượt trừ,Số dư trước,Số dư sau,Mã thiết kế,Request ID\n");

        for (CutJob row : rows) {
            CutJobV2Response dto = CutJobV2Response.fromEntity(row);
            sb.append(csvCell(dto.getId())).append(',')
                    .append(csvCell(dto.getCutAt() != null ? CSV_DT.format(dto.getCutAt()) : "")).append(',')
                    .append(csvCell(dto.getVehicleLabel())).append(',')
                    .append(csvCell(dto.getPartLabel())).append(',')
                    .append(csvCell(dto.getUsername())).append(',');
            if (scope.isAdmin()) {
                sb.append(csvCell(dto.getDealerName())).append(',');
            }
            sb.append(csvCell(dto.getDeviceName())).append(',')
                    .append(csvCell(dto.getFilmUsage())).append(',')
                    .append(csvCell(dto.getFilmUsageMeters() != null ? dto.getFilmUsageMeters().stripTrailingZeros().toPlainString() : "")).append(',')
                    .append(csvCell(dto.getDuration())).append(',')
                    .append(csvCell(translateOutcome(dto.getOutcome()))).append(',')
                    .append(csvCell(dto.getStatus())).append(',')
                    .append(csvCell(dto.getCutsConsumed())).append(',')
                    .append(csvCell(dto.getBalanceBefore())).append(',')
                    .append(csvCell(dto.getBalanceAfter())).append(',')
                    .append(csvCell(dto.getDesignId())).append(',')
                    .append(csvCell(dto.getRequestId()))
                    .append('\n');
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private ScopeContext resolveScope(Long requestedDealerId) {
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();
        if (!isAdmin && !isAgent) {
            throw new ForbiddenException("Chỉ ADMIN hoặc AGENT mới có quyền xem lịch sử cắt.", ErrorCodes.FORBIDDEN);
        }

        if (isAdmin) {
            return new ScopeContext(true, requestedDealerId);
        }

        User currentUser = currentUserService.getCurrentUser();
        Dealer agentDealer = resolveAgentDealer(currentUser);
        if (agentDealer == null) {
            throw new ForbiddenException(
                    "Tài khoản đại lý này chưa được liên kết với đại lý nào.",
                    ErrorCodes.DEALER_NOT_LINKED
            );
        }
        if (requestedDealerId != null && !Objects.equals(requestedDealerId, agentDealer.getId())) {
            throw new ForbiddenException(
                    "Bạn không có quyền truy cập lịch sử cắt của đại lý khác.",
                    ErrorCodes.FORBIDDEN
            );
        }
        return new ScopeContext(false, agentDealer.getId());
    }

    private Dealer resolveAgentDealer(User agentUser) {
        if (agentUser == null) {
            return null;
        }
        if (agentUser.getDealer() != null && !agentUser.getDealer().isDeleted()) {
            return agentUser.getDealer();
        }
        Optional<Dealer> linked = dealerRepository.findByAgentUserIdAndDeletedFalse(agentUser.getId());
        return linked.orElse(null);
    }

    private static String translateOutcome(String outcome) {
        if (outcome == null) return "";
        return switch (outcome.toUpperCase(Locale.ROOT)) {
            case "COMPLETED" -> "Hoàn tất";
            case "RECUT" -> "Cắt lại";
            case "MISALIGNED" -> "Lệch dao";
            default -> outcome;
        };
    }

    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String s = String.valueOf(value).replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s + "\"";
        }
        return s;
    }

    private record ScopeContext(boolean isAdmin, Long effectiveDealerId) {
    }
}
