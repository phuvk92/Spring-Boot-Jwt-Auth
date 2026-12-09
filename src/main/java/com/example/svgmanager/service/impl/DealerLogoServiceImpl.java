package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.internal.v2.InternalBrandingV2Response;
import com.example.svgmanager.dto.internal.v2.InternalDealerBrandingDetail;
import com.example.svgmanager.dto.internal.v2.InternalDealerBrandingSummary;
import com.example.svgmanager.dto.response.DealerLogoEventResponse;
import com.example.svgmanager.dto.response.DealerLogoResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DealerLogoEvent;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.InvalidSvgException;
import com.example.svgmanager.exception.PayloadTooLargeException;
import com.example.svgmanager.exception.ResourceNotFoundException;
import com.example.svgmanager.repository.DealerLogoEventRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.DealerLogoService;
import com.example.svgmanager.service.FileStorageService;
import com.example.svgmanager.service.SvgSanitizerService;
import com.example.svgmanager.util.FileUtils;
import jakarta.persistence.criteria.Predicate;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DealerLogoServiceImpl implements DealerLogoService {

    private static final Logger log = LoggerFactory.getLogger(DealerLogoServiceImpl.class);

    private static final long MAX_TOTAL_PIXELS = 16_777_216L; // 16MP decompression bomb cap
    private static final Pattern NUMBER_PREFIX_PATTERN = Pattern.compile("^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(px)?\\s*$", Pattern.CASE_INSENSITIVE);

    private final DealerRepository dealerRepository;
    private final DealerLogoEventRepository dealerLogoEventRepository;
    private final CurrentUserService currentUserService;
    private final FileStorageService fileStorageService;
    private final SvgSanitizerService svgSanitizerService;
    private final AuditLogService auditLogService;
    private final long maxFileSizeBytes;
    private final int maxWidth;
    private final int maxHeight;

    public DealerLogoServiceImpl(
            DealerRepository dealerRepository,
            DealerLogoEventRepository dealerLogoEventRepository,
            CurrentUserService currentUserService,
            FileStorageService fileStorageService,
            SvgSanitizerService svgSanitizerService,
            AuditLogService auditLogService,
            @Value("${app.dealer-logo.max-file-size-bytes:2097152}") long maxFileSizeBytes,
            @Value("${app.dealer-logo.max-width:4096}") int maxWidth,
            @Value("${app.dealer-logo.max-height:4096}") int maxHeight
    ) {
        this.dealerRepository = dealerRepository;
        this.dealerLogoEventRepository = dealerLogoEventRepository;
        this.currentUserService = currentUserService;
        this.fileStorageService = fileStorageService;
        this.svgSanitizerService = svgSanitizerService;
        this.auditLogService = auditLogService;
        this.maxFileSizeBytes = maxFileSizeBytes > 0 ? maxFileSizeBytes : 2_097_152L;
        this.maxWidth = maxWidth > 0 ? maxWidth : 4096;
        this.maxHeight = maxHeight > 0 ? maxHeight : 4096;
    }

    // -----------------------------------------------------------------------
    // Dealer Self-Service (AGENT)
    // -----------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public DealerLogoResponse getMyDealerLogo() {
        Dealer dealer = resolveCurrentAgentDealer(false);
        return toDealerLogoResponse(dealer, "/api/v2/dealers/me/logo/file");
    }

    @Override
    @Transactional
    public DealerLogoResponse uploadMyDealerLogo(MultipartFile file) {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = resolveCurrentAgentDealer(true);
        return saveOrUpdateDealerLogo(dealer, file, currentUser, "/api/v2/dealers/me/logo/file");
    }

    @Override
    @Transactional
    public DealerLogoResponse deleteMyDealerLogo() {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = resolveCurrentAgentDealer(true);
        return performDeleteDealerLogo(dealer, currentUser, "/api/v2/dealers/me/logo/file");
    }

    @Override
    @Transactional(readOnly = true)
    public DealerLogoBinary loadMyDealerLogoFile() {
        Dealer dealer = resolveCurrentAgentDealer(false);
        return loadBinaryForDealer(dealer);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DealerLogoEventResponse> getMyDealerLogoHistory(int page, int size) {
        Dealer dealer = resolveCurrentAgentDealer(false);
        return queryLogoHistory(dealer.getId(), null, page, size);
    }

    // -----------------------------------------------------------------------
    // Admin Management (ADMIN)
    // -----------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public DealerLogoResponse getDealerLogo(Long dealerId) {
        Dealer dealer = dealerRepository.findByIdAndDeletedFalse(dealerId)
                .orElseThrow(() -> new ResourceNotFoundException("Đại lý không tồn tại với ID: " + dealerId));
        return toDealerLogoResponse(dealer, "/api/v2/dealers/" + dealer.getId() + "/logo/file");
    }

    @Override
    @Transactional
    public DealerLogoResponse uploadDealerLogo(Long dealerId, MultipartFile file) {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = dealerRepository.findByIdForUpdate(dealerId)
                .orElseThrow(() -> new ResourceNotFoundException("Đại lý không tồn tại với ID: " + dealerId));
        return saveOrUpdateDealerLogo(dealer, file, currentUser, "/api/v2/dealers/" + dealer.getId() + "/logo/file");
    }

    @Override
    @Transactional
    public DealerLogoResponse deleteDealerLogo(Long dealerId) {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = dealerRepository.findByIdForUpdate(dealerId)
                .orElseThrow(() -> new ResourceNotFoundException("Đại lý không tồn tại với ID: " + dealerId));
        return performDeleteDealerLogo(dealer, currentUser, "/api/v2/dealers/" + dealer.getId() + "/logo/file");
    }

    @Override
    @Transactional(readOnly = true)
    public DealerLogoBinary loadDealerLogoFile(Long dealerId) {
        Dealer dealer = dealerRepository.findByIdAndDeletedFalse(dealerId)
                .orElseThrow(() -> new ResourceNotFoundException("Đại lý không tồn tại với ID: " + dealerId));
        return loadBinaryForDealer(dealer);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DealerLogoEventResponse> getDealerLogoHistory(Long dealerId, String action, int page, int size) {
        Long effectiveDealerId = dealerId;
        if (!currentUserService.isAdmin()) {
            Dealer ownDealer = resolveCurrentAgentDealer(false);
            if (dealerId != null && !ownDealer.getId().equals(dealerId)) {
                throw new ForbiddenException("Không có quyền xem lịch sử logo của đại lý khác", ErrorCodes.FORBIDDEN);
            }
            effectiveDealerId = ownDealer.getId();
        }
        return queryLogoHistory(effectiveDealerId, action, page, size);
    }

    // -----------------------------------------------------------------------
    // Internal Cutting App V2
    // -----------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public InternalBrandingV2Response getInternalBrandingForCurrentUser() {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = currentUser.getDealer();
        if (dealer != null && dealer.isDeleted()) {
            dealer = null;
        }
        InternalDealerBrandingSummary summary = buildDealerBrandingSummary(dealer);

        boolean hasLogo = summary != null && summary.branding() != null && summary.branding().hasLogo();
        String logoUrl = hasLogo ? summary.branding().logoUrl() : null;
        long logoVersion = summary != null && summary.branding() != null && summary.branding().logoVersion() != null
                ? summary.branding().logoVersion() : 0L;
        LocalDateTime logoUpdatedAt = hasLogo ? summary.branding().logoUpdatedAt() : null;
        long effectiveDealerId = dealer != null ? dealer.getId() : 0L;
        String etag = "\"branding-u" + currentUser.getId() + "-d" + effectiveDealerId + "-v" + logoVersion + "\"";

        return new InternalBrandingV2Response(
                summary,
                hasLogo,
                logoUrl,
                logoVersion,
                logoUpdatedAt,
                "PCUT",
                etag
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DealerLogoBinary loadInternalBrandingLogoForCurrentUser() {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = currentUser.getDealer();
        if (dealer == null || dealer.isDeleted()) {
            throw new ResourceNotFoundException("Người dùng chưa thuộc đại lý nào có logo riêng", ErrorCodes.DEALER_LOGO_NOT_FOUND);
        }
        return loadBinaryForDealer(dealer);
    }

    @Override
    public InternalDealerBrandingSummary buildDealerBrandingSummary(Dealer dealer) {
        if (dealer == null || dealer.isDeleted()) {
            return null;
        }
        boolean hasLogo = dealer.hasLogo();
        long version = dealer.getLogoVersion();
        String logoUrl = hasLogo ? ("/api/internal/v2/branding/logo?v=" + version) : null;
        String etag = hasLogo ? buildLogoEtag(dealer) : ("\"dealer-" + dealer.getId() + "-v" + version + "-default\"");

        InternalDealerBrandingDetail detail = new InternalDealerBrandingDetail(
                hasLogo,
                logoUrl,
                version,
                hasLogo ? dealer.getLogoUpdatedAt() : null,
                etag,
                hasLogo ? dealer.getLogoContentType() : null,
                hasLogo ? dealer.getLogoFileSize() : null,
                hasLogo ? dealer.getLogoWidth() : null,
                hasLogo ? dealer.getLogoHeight() : null,
                !hasLogo
        );
        return new InternalDealerBrandingSummary(dealer.getId(), dealer.getCode(), dealer.getName(), detail);
    }

    // -----------------------------------------------------------------------
    // Core Logo Operations & Security Validation
    // -----------------------------------------------------------------------

    private Dealer resolveCurrentAgentDealer(boolean forUpdate) {
        User currentUser = currentUserService.getCurrentUser();
        Dealer dealer = currentUser.getDealer();
        if (dealer == null || dealer.isDeleted()) {
            dealer = dealerRepository.findByAgentUserIdAndDeletedFalse(currentUser.getId()).orElse(null);
        }
        if (dealer == null || dealer.isDeleted()) {
            throw new ForbiddenException("Tài khoản chưa được liên kết với đại lý hợp lệ", ErrorCodes.DEALER_NOT_LINKED);
        }
        if (!forUpdate) {
            return dealer;
        }
        final Long resolvedId = dealer.getId();
        return dealerRepository.findByIdForUpdate(resolvedId)
                .orElseThrow(() -> new ResourceNotFoundException("Đại lý không tồn tại với ID: " + resolvedId));
    }

    private DealerLogoResponse saveOrUpdateDealerLogo(Dealer dealer, MultipartFile file, User actor, String baseFilePath) {
        ValidatedLogo validated = validateAndPrepareLogo(file);

        String serverFilename = "dealer-logo-" + dealer.getId() + "-" + UUID.randomUUID() + "." + validated.canonicalExtension();
        String newStorageKey = fileStorageService.storeFile(validated.bytes(), serverFilename);
        String oldStorageKey = dealer.getLogoStorageKey();
        boolean isUpdate = StringUtils.hasText(oldStorageKey);

        long nextVersion = dealer.getLogoVersion() + 1L;
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        dealer.setLogoStorageKey(newStorageKey);
        dealer.setLogoOriginalFilename(truncate(validated.cleanFilename(), 255));
        dealer.setLogoContentType(validated.contentType());
        dealer.setLogoFileSize((long) validated.bytes().length);
        dealer.setLogoWidth(validated.width());
        dealer.setLogoHeight(validated.height());
        dealer.setLogoSha256(validated.sha256());
        dealer.setLogoVersion(nextVersion);
        dealer.setLogoUpdatedAt(nowUtc);
        dealer.setLogoUpdatedBy(actor.getUsername());
        dealer.setLogoUpdatedByUserId(actor.getId());

        dealerRepository.saveAndFlush(dealer);

        registerStorageLifecycleHooks(oldStorageKey, newStorageKey);

        String action = isUpdate ? "DEALER_LOGO_UPDATED" : "DEALER_LOGO_CREATED";
        String details = String.format("Logo %s: file='%s', type='%s', size=%d bytes, dims=%sx%s, version=%d",
                isUpdate ? "updated" : "created",
                validated.cleanFilename(),
                validated.contentType(),
                validated.bytes().length,
                validated.width() != null ? validated.width() : "auto",
                validated.height() != null ? validated.height() : "auto",
                nextVersion);

        recordLogoHistoryAndAudit(dealer, actor, action, nextVersion, validated.cleanFilename(),
                validated.contentType(), (long) validated.bytes().length, details);

        log.info("[{}] dealerId={}, dealerCode='{}', version={}, actor='{}', filename='{}', size={}",
                action, dealer.getId(), dealer.getCode(), nextVersion, actor.getUsername(),
                validated.cleanFilename(), validated.bytes().length);

        return toDealerLogoResponse(dealer, baseFilePath);
    }

    private DealerLogoResponse performDeleteDealerLogo(Dealer dealer, User actor, String baseFilePath) {
        if (!dealer.hasLogo()) {
            throw new ResourceNotFoundException("Đại lý chưa có logo để xóa", ErrorCodes.DEALER_LOGO_NOT_FOUND);
        }

        String oldStorageKey = dealer.getLogoStorageKey();
        String prevFilename = dealer.getLogoOriginalFilename();
        String prevContentType = dealer.getLogoContentType();
        Long prevSize = dealer.getLogoFileSize();
        long nextVersion = dealer.getLogoVersion() + 1L;
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        dealer.setLogoStorageKey(null);
        dealer.setLogoOriginalFilename(null);
        dealer.setLogoContentType(null);
        dealer.setLogoFileSize(null);
        dealer.setLogoWidth(null);
        dealer.setLogoHeight(null);
        dealer.setLogoSha256(null);
        dealer.setLogoVersion(nextVersion);
        dealer.setLogoUpdatedAt(nowUtc);
        dealer.setLogoUpdatedBy(actor.getUsername());
        dealer.setLogoUpdatedByUserId(actor.getId());

        dealerRepository.saveAndFlush(dealer);

        registerStorageLifecycleHooks(oldStorageKey, null);

        String details = String.format("Logo deleted: previousFile='%s', version=%d",
                prevFilename != null ? prevFilename : "unknown", nextVersion);
        recordLogoHistoryAndAudit(dealer, actor, "DEALER_LOGO_DELETED", nextVersion, prevFilename,
                prevContentType, prevSize, details);

        log.info("[DEALER_LOGO_DELETED] dealerId={}, dealerCode='{}', version={}, actor='{}'",
                dealer.getId(), dealer.getCode(), nextVersion, actor.getUsername());

        return toDealerLogoResponse(dealer, baseFilePath);
    }

    private void registerStorageLifecycleHooks(String oldStorageKey, String newStorageKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    if (StringUtils.hasText(oldStorageKey) && !oldStorageKey.equals(newStorageKey)) {
                        fileStorageService.deleteFile(oldStorageKey);
                    }
                }

                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED && StringUtils.hasText(newStorageKey)) {
                        fileStorageService.deleteFile(newStorageKey);
                    }
                }
            });
        } else {
            if (StringUtils.hasText(oldStorageKey) && !oldStorageKey.equals(newStorageKey)) {
                fileStorageService.deleteFile(oldStorageKey);
            }
        }
    }

    private void recordLogoHistoryAndAudit(Dealer dealer, User actor, String action, long logoVersion,
                                           String originalFilename, String contentType, Long fileSize, String details) {
        DealerLogoEvent event = new DealerLogoEvent();
        event.setDealerId(dealer.getId());
        event.setDealerCode(dealer.getCode());
        event.setDealerName(dealer.getName());
        event.setActorUserId(actor.getId());
        event.setActorUsername(actor.getUsername());
        event.setActorRole(actor.getRole() != null ? actor.getRole().name() : "UNKNOWN");
        event.setAction(action);
        event.setLogoVersion(logoVersion);
        event.setResult("SUCCESS");
        event.setOriginalFilename(truncate(originalFilename, 255));
        event.setContentType(truncate(contentType, 100));
        event.setFileSize(fileSize);
        event.setDetails(details);
        dealerLogoEventRepository.save(event);

        auditLogService.log(
                actor.getUsername(),
                actor.getRole() != null ? actor.getRole().name() : "UNKNOWN",
                action,
                "DealerLogo",
                dealer.getId(),
                dealer.getId(),
                dealer.getName(),
                null,
                "SUCCESS",
                null,
                null,
                details
        );
    }

    private DealerLogoBinary loadBinaryForDealer(Dealer dealer) {
        if (!dealer.hasLogo()) {
            throw new ResourceNotFoundException("Đại lý chưa cấu hình logo", ErrorCodes.DEALER_LOGO_NOT_FOUND);
        }
        byte[] bytes = fileStorageService.loadFileAsBytes(dealer.getLogoStorageKey());
        String filename = StringUtils.hasText(dealer.getLogoOriginalFilename())
                ? dealer.getLogoOriginalFilename()
                : ("dealer-logo-" + dealer.getId() + "." + extensionFromContentType(dealer.getLogoContentType()));
        String contentType = StringUtils.hasText(dealer.getLogoContentType())
                ? dealer.getLogoContentType()
                : "application/octet-stream";
        return new DealerLogoBinary(
                dealer.getId(),
                dealer.getCode(),
                bytes,
                sanitizeDownloadFilename(filename),
                contentType,
                dealer.getLogoVersion(),
                buildLogoEtag(dealer)
        );
    }

    private PageResponse<DealerLogoEventResponse> queryLogoHistory(Long dealerId, String action, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        final Long targetDealerId = dealerId;
        final String targetAction = StringUtils.hasText(action) ? action.trim().toUpperCase(Locale.ROOT) : null;

        Specification<DealerLogoEvent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (targetDealerId != null) {
                predicates.add(cb.equal(root.get("dealerId"), targetDealerId));
            }
            if (targetAction != null) {
                predicates.add(cb.equal(cb.upper(root.get("action")), targetAction));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<DealerLogoEvent> result = dealerLogoEventRepository.findAll(spec, pageable);
        List<DealerLogoEventResponse> items = result.getContent().stream()
                .map(DealerLogoEventResponse::from)
                .toList();

        return PageResponse.<DealerLogoEventResponse>builder()
                .content(items)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .first(result.isFirst())
                .last(result.isLast())
                .build();
    }

    private DealerLogoResponse toDealerLogoResponse(Dealer dealer, String baseFilePath) {
        boolean hasLogo = dealer.hasLogo();
        long version = dealer.getLogoVersion();
        String logoUrl = hasLogo ? (baseFilePath + "?v=" + version) : null;
        String downloadUrl = hasLogo ? (baseFilePath + "?download=true&v=" + version) : null;
        return new DealerLogoResponse(
                dealer.getId(),
                dealer.getCode(),
                dealer.getName(),
                hasLogo,
                logoUrl,
                downloadUrl,
                hasLogo ? dealer.getLogoOriginalFilename() : null,
                hasLogo ? dealer.getLogoContentType() : null,
                hasLogo ? dealer.getLogoFileSize() : null,
                hasLogo ? dealer.getLogoWidth() : null,
                hasLogo ? dealer.getLogoHeight() : null,
                version,
                hasLogo ? buildLogoEtag(dealer) : null,
                dealer.getLogoUpdatedAt(),
                dealer.getLogoUpdatedBy(),
                maxFileSizeBytes
        );
    }

    // -----------------------------------------------------------------------
    // File Validation (Extension + MIME + Magic Bytes + Dimensions + SVG)
    // -----------------------------------------------------------------------

    private record ValidatedLogo(
            String cleanFilename,
            String canonicalExtension,
            String contentType,
            byte[] bytes,
            Integer width,
            Integer height,
            String sha256
    ) {}

    private ValidatedLogo validateAndPrepareLogo(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("Vui lòng chọn file logo hợp lệ (không được để trống)", ErrorCodes.DEALER_LOGO_INVALID);
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new PayloadTooLargeException(
                    "Kích thước file logo vượt quá giới hạn tối đa " + formatMaxMb(maxFileSizeBytes),
                    ErrorCodes.DEALER_LOGO_TOO_LARGE
            );
        }

        String cleanFilename = FileUtils.getCleanFilename(file.getOriginalFilename());
        String ext = FileUtils.getFileExtension(cleanFilename).toLowerCase(Locale.ROOT);
        String declaredMime = normalizeContentType(file.getContentType());

        byte[] rawBytes;
        try {
            rawBytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Không thể đọc dữ liệu file logo tải lên", ErrorCodes.DEALER_LOGO_INVALID);
        }

        if (rawBytes.length == 0) {
            throw new BadRequestException("File logo không có dữ liệu", ErrorCodes.DEALER_LOGO_INVALID);
        }
        if (rawBytes.length > maxFileSizeBytes) {
            throw new PayloadTooLargeException(
                    "Kích thước file logo vượt quá giới hạn tối đa " + formatMaxMb(maxFileSizeBytes),
                    ErrorCodes.DEALER_LOGO_TOO_LARGE
            );
        }

        byte[] finalBytes;
        String canonicalExt;
        String canonicalMime;
        Integer width;
        Integer height;

        switch (ext) {
            case "png" -> {
                if (!isAllowedMime(declaredMime, "image/png", "image/x-png")) {
                    throw new BadRequestException("Content-Type không hợp lệ cho file PNG: " + declaredMime, ErrorCodes.UNSUPPORTED_FORMAT);
                }
                if (!isPngMagic(rawBytes)) {
                    throw new BadRequestException("Nội dung file không đúng định dạng ảnh PNG hợp lệ", ErrorCodes.UNSUPPORTED_FORMAT);
                }
                int[] dims = validateAndReadRasterDimensions(rawBytes, "png");
                width = dims[0];
                height = dims[1];
                finalBytes = rawBytes;
                canonicalExt = "png";
                canonicalMime = "image/png";
            }
            case "jpg", "jpeg" -> {
                if (!isAllowedMime(declaredMime, "image/jpeg", "image/jpg", "image/pjpeg")) {
                    throw new BadRequestException("Content-Type không hợp lệ cho file JPG/JPEG: " + declaredMime, ErrorCodes.UNSUPPORTED_FORMAT);
                }
                if (!isJpegMagic(rawBytes)) {
                    throw new BadRequestException("Nội dung file không đúng định dạng ảnh JPEG hợp lệ", ErrorCodes.UNSUPPORTED_FORMAT);
                }
                int[] dims = validateAndReadRasterDimensions(rawBytes, "jpeg");
                width = dims[0];
                height = dims[1];
                finalBytes = rawBytes;
                canonicalExt = "jpg";
                canonicalMime = "image/jpeg";
            }
            case "webp" -> {
                if (!isAllowedMime(declaredMime, "image/webp")) {
                    throw new BadRequestException("Content-Type không hợp lệ cho file WEBP: " + declaredMime, ErrorCodes.UNSUPPORTED_FORMAT);
                }
                if (!isWebpMagic(rawBytes)) {
                    throw new BadRequestException("Nội dung file không đúng định dạng ảnh WEBP hợp lệ", ErrorCodes.UNSUPPORTED_FORMAT);
                }
                int[] dims = parseAndValidateWebpDimensions(rawBytes);
                width = dims[0];
                height = dims[1];
                finalBytes = rawBytes;
                canonicalExt = "webp";
                canonicalMime = "image/webp";
            }
            case "svg" -> {
                if (!isAllowedMime(declaredMime, "image/svg+xml")) {
                    throw new BadRequestException("Content-Type không hợp lệ cho file SVG: " + declaredMime, ErrorCodes.UNSUPPORTED_FORMAT);
                }
                try {
                    finalBytes = svgSanitizerService.sanitizeAndValidateSvg(rawBytes);
                } catch (InvalidSvgException e) {
                    throw e;
                }
                if (finalBytes.length > maxFileSizeBytes) {
                    throw new PayloadTooLargeException(
                            "Kích thước file SVG sau làm sạch vượt quá giới hạn tối đa " + formatMaxMb(maxFileSizeBytes),
                            ErrorCodes.DEALER_LOGO_TOO_LARGE
                    );
                }
                int[] dims = extractSvgDimensions(finalBytes);
                width = dims != null ? dims[0] : null;
                height = dims != null ? dims[1] : null;
                canonicalExt = "svg";
                canonicalMime = "image/svg+xml";
            }
            default -> throw new BadRequestException(
                    "Định dạng logo không được hỗ trợ. Chỉ chấp nhận PNG, JPG/JPEG, WEBP hoặc SVG",
                    ErrorCodes.UNSUPPORTED_FORMAT
            );
        }

        return new ValidatedLogo(
                cleanFilename,
                canonicalExt,
                canonicalMime,
                finalBytes,
                width,
                height,
                computeSha256Hex(finalBytes)
        );
    }

    private int[] validateAndReadRasterDimensions(byte[] bytes, String formatName) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (iis == null) {
                throw new BadRequestException("Không thể phân tích luồng dữ liệu ảnh", ErrorCodes.DEALER_LOGO_INVALID);
            }
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(formatName);
            if (!readers.hasNext()) {
                throw new BadRequestException("Không hỗ trợ đọc định dạng ảnh: " + formatName, ErrorCodes.UNSUPPORTED_FORMAT);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                validateDimensionBounds(w, h);
                BufferedImage img = reader.read(0);
                if (img == null) {
                    throw new BadRequestException("File ảnh bị hỏng hoặc không thể giải mã", ErrorCodes.DEALER_LOGO_INVALID);
                }
                return new int[]{w, h};
            } finally {
                reader.dispose();
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("File ảnh không hợp lệ hoặc bị hỏng: " + e.getMessage(), ErrorCodes.DEALER_LOGO_INVALID);
        }
    }

    private int[] parseAndValidateWebpDimensions(byte[] b) {
        if (b.length < 30) {
            throw new BadRequestException("File WEBP quá ngắn hoặc bị hỏng", ErrorCodes.DEALER_LOGO_INVALID);
        }
        String chunk = new String(b, 12, 4, StandardCharsets.US_ASCII);
        int width;
        int height;
        if ("VP8X".equals(chunk)) {
            width = ((b[24] & 0xFF) | ((b[25] & 0xFF) << 8) | ((b[26] & 0xFF) << 16)) + 1;
            height = ((b[27] & 0xFF) | ((b[28] & 0xFF) << 8) | ((b[29] & 0xFF) << 16)) + 1;
        } else if ("VP8L".equals(chunk)) {
            if (b[20] != 0x2F) {
                throw new BadRequestException("Header VP8L của file WEBP không hợp lệ", ErrorCodes.DEALER_LOGO_INVALID);
            }
            int bits = (b[21] & 0xFF) | ((b[22] & 0xFF) << 8) | ((b[23] & 0xFF) << 16) | ((b[24] & 0xFF) << 24);
            width = (bits & 0x3FFF) + 1;
            height = ((bits >> 14) & 0x3FFF) + 1;
        } else if ("VP8 ".equals(chunk)) {
            if ((b[20] & 0x01) != 0 || (b[23] & 0xFF) != 0x9D || (b[24] & 0xFF) != 0x01 || (b[25] & 0xFF) != 0x2A) {
                throw new BadRequestException("Header VP8 của file WEBP không hợp lệ", ErrorCodes.DEALER_LOGO_INVALID);
            }
            width = (b[26] & 0xFF) | ((b[27] & 0x3F) << 8);
            height = (b[28] & 0xFF) | ((b[29] & 0x3F) << 8);
        } else {
            throw new BadRequestException("Chunk WEBP không được hỗ trợ: " + chunk, ErrorCodes.DEALER_LOGO_INVALID);
        }
        validateDimensionBounds(width, height);
        return new int[]{width, height};
    }

    private void validateDimensionBounds(int w, int h) {
        if (w <= 0 || h <= 0) {
            throw new BadRequestException("Kích thước ảnh không hợp lệ", ErrorCodes.DEALER_LOGO_INVALID);
        }
        if (w > maxWidth || h > maxHeight || (long) w * h > MAX_TOTAL_PIXELS) {
            throw new BadRequestException(
                    String.format("Kích thước ảnh (%dx%d) vượt quá giới hạn tối đa (%dx%d)", w, h, maxWidth, maxHeight),
                    ErrorCodes.DEALER_LOGO_INVALID
            );
        }
    }

    private int[] extractSvgDimensions(byte[] svgBytes) {
        try {
            Document doc = Jsoup.parse(new String(svgBytes, StandardCharsets.UTF_8), "", Parser.xmlParser());
            Element svg = doc.selectFirst("svg");
            if (svg == null) return null;
            Integer w = parseSvgPixelAttr(svg.attr("width"));
            Integer h = parseSvgPixelAttr(svg.attr("height"));
            if ((w == null || h == null) && svg.hasAttr("viewBox")) {
                String[] parts = svg.attr("viewBox").trim().split("[\\s,]+");
                if (parts.length == 4) {
                    w = (int) Math.round(Double.parseDouble(parts[2]));
                    h = (int) Math.round(Double.parseDouble(parts[3]));
                }
            }
            if (w != null && h != null && w > 0 && h > 0) {
                return new int[]{w, h};
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Integer parseSvgPixelAttr(String val) {
        if (!StringUtils.hasText(val)) return null;
        Matcher m = NUMBER_PREFIX_PATTERN.matcher(val);
        if (m.matches()) {
            int rounded = (int) Math.round(Double.parseDouble(m.group(1)));
            return rounded > 0 ? rounded : null;
        }
        return null;
    }

    private static boolean isPngMagic(byte[] b) {
        return b.length >= 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
    }

    private static boolean isJpegMagic(byte[] b) {
        return b.length >= 3
                && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isWebpMagic(byte[] b) {
        return b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static String normalizeContentType(String raw) {
        if (!StringUtils.hasText(raw)) return "";
        int semi = raw.indexOf(';');
        String base = (semi >= 0 ? raw.substring(0, semi) : raw).trim().toLowerCase(Locale.ROOT);
        return base;
    }

    private static boolean isAllowedMime(String actual, String... allowed) {
        if (!StringUtils.hasText(actual)) return false;
        for (String candidate : allowed) {
            if (candidate.equalsIgnoreCase(actual)) {
                return true;
            }
        }
        return false;
    }

    private static String computeSha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private static String buildLogoEtag(Dealer dealer) {
        String sha = dealer.getLogoSha256();
        String suffix = (sha != null && sha.length() >= 12) ? sha.substring(0, 12) : "0";
        return "\"dealer-" + dealer.getId() + "-v" + dealer.getLogoVersion() + "-" + suffix + "\"";
    }

    private static String extensionFromContentType(String contentType) {
        if (contentType == null) return "png";
        return switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/jpeg", "image/jpg" -> "jpg";
            case "image/webp" -> "webp";
            case "image/svg+xml" -> "svg";
            default -> "png";
        };
    }

    private static String sanitizeDownloadFilename(String filename) {
        String clean = filename.replaceAll("[\\r\\n\"\\\\]", "_").trim();
        return clean.isEmpty() ? "dealer-logo.png" : clean;
    }

    private static String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }

    private static String formatMaxMb(long bytes) {
        if (bytes % (1024 * 1024) == 0) {
            return (bytes / (1024 * 1024)) + " MB";
        }
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
