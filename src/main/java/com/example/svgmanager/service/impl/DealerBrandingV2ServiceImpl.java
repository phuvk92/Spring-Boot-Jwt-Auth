package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.request.UpdateDealerBrandingRequest;
import com.example.svgmanager.dto.response.DealerBrandingV2Response;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DealerBranding;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.PayloadTooLargeException;
import com.example.svgmanager.exception.ResourceNotFoundException;
import com.example.svgmanager.repository.DealerBrandingRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.DealerBrandingV2Service;
import com.example.svgmanager.service.FileStorageService;
import com.example.svgmanager.util.FileUtils;
import org.springframework.beans.factory.annotation.Value;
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
import java.util.*;

@Service
public class DealerBrandingV2ServiceImpl implements DealerBrandingV2Service {

    private static final Set<String> PRIMARY_COLORS = Set.of("#2563C9", "#7C3AED", "#2E7D5B", "#C2452D", "#35342F");
    private static final Set<String> SECONDARY_COLORS = Set.of("#F0A32A", "#2E7D5B", "#7C3AED", "#C2452D", "#35342F");
    private static final Set<String> THEMES = Set.of("light", "dark", "system");
    private static final long MAX_TOTAL_PIXELS = 16_777_216L;

    private final CurrentUserService currentUserService;
    private final DealerRepository dealerRepository;
    private final DealerBrandingRepository dealerBrandingRepository;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;
    private final long maxFileSizeBytes;

    public DealerBrandingV2ServiceImpl(
            CurrentUserService currentUserService,
            DealerRepository dealerRepository,
            DealerBrandingRepository dealerBrandingRepository,
            FileStorageService fileStorageService,
            AuditLogService auditLogService,
            @Value("${app.dealer.logo.max-size-bytes:2097152}") long maxFileSizeBytes
    ) {
        this.currentUserService = currentUserService;
        this.dealerRepository = dealerRepository;
        this.dealerBrandingRepository = dealerBrandingRepository;
        this.fileStorageService = fileStorageService;
        this.auditLogService = auditLogService;
        this.maxFileSizeBytes = Math.max(65_536L, maxFileSizeBytes);
    }

    @Override
    @Transactional(readOnly = true)
    public DealerBrandingV2Response getMyBranding() {
        Dealer dealer = requireAgentDealer();
        DealerBranding branding = dealerBrandingRepository.findById(dealer.getId()).orElse(null);
        return toResponse(dealer, branding);
    }

    @Override
    @Transactional
    public DealerBrandingV2Response updateMyBranding(UpdateDealerBrandingRequest request) {
        User actor = currentUserService.getCurrentUser();
        Dealer dealer = requireAgentDealer();
        DealerBranding branding = dealerBrandingRepository.findById(dealer.getId())
                .orElseGet(() -> {
                    DealerBranding created = new DealerBranding();
                    created.setDealer(dealer);
                    return created;
                });

        if (request.getDisplayName() != null) {
            branding.setDisplayName(trimOrNull(request.getDisplayName(), 255));
        }
        if (request.getSlogan() != null) {
            branding.setSlogan(trimOrNull(request.getSlogan(), 255));
        }
        if (request.getHotline() != null) {
            branding.setHotline(trimOrNull(request.getHotline(), 50));
        }
        if (request.getPrimaryColor() != null) {
            String color = request.getPrimaryColor().trim().toUpperCase(Locale.ROOT);
            if (!color.isEmpty()) {
                if (!PRIMARY_COLORS.contains(color)) {
                    throw new BadRequestException("Màu chủ đạo không thuộc bảng màu cho phép.", "INVALID_PRIMARY_COLOR", "primaryColor");
                }
                branding.setPrimaryColor(color);
            }
        }
        if (request.getSecondaryColor() != null) {
            String sec = request.getSecondaryColor().trim().toUpperCase(Locale.ROOT);
            if (sec.isEmpty()) {
                branding.setSecondaryColor(null);
            } else {
                if (!SECONDARY_COLORS.contains(sec)) {
                    throw new BadRequestException("Màu phụ không thuộc bảng màu cho phép.", "INVALID_SECONDARY_COLOR", "secondaryColor");
                }
                branding.setSecondaryColor(sec);
            }
        }
        if (request.getTheme() != null) {
            String theme = request.getTheme().trim().toLowerCase(Locale.ROOT);
            if (!theme.isEmpty()) {
                if (!THEMES.contains(theme)) {
                    throw new BadRequestException("Giao diện phải là light, dark hoặc system.", "INVALID_THEME", "theme");
                }
                branding.setTheme(theme);
            }
        }
        if (request.getAllowWorkerThemeToggle() != null) {
            branding.setAllowWorkerThemeToggle(request.getAllowWorkerThemeToggle());
        }
        if (request.getShowDealerNameNextToLogo() != null) {
            branding.setShowDealerNameNextToLogo(request.getShowDealerNameNextToLogo());
        }
        if (request.getProtectScreenCapture() != null) {
            branding.setProtectScreenCapture(request.getProtectScreenCapture());
        }
        if (request.getReceiptFooter() != null) {
            branding.setReceiptFooter(trimOrNull(request.getReceiptFooter(), 500));
        }
        if (request.getPrintLogoOnReceipt() != null) {
            branding.setPrintLogoOnReceipt(request.getPrintLogoOnReceipt());
        }
        if (request.getWatermarkPdf() != null) {
            branding.setWatermarkPdf(request.getWatermarkPdf());
        }

        DealerBranding saved = dealerBrandingRepository.save(branding);
        if (auditLogService != null) {
            auditLogService.log(
                    actor.getUsername(),
                    actor.getRole() != null ? actor.getRole().name() : "AGENT",
                    "DEALER_BRANDING_UPDATED",
                    "DealerBranding",
                    dealer.getId(),
                    dealer.getId(),
                    dealer.getName(),
                    null,
                    "SUCCESS",
                    null,
                    null,
                    "Cập nhật nhận diện riêng của đại lý " + dealer.getCode()
            );
        }
        return toResponse(dealer, saved);
    }

    @Override
    @Transactional
    public DealerBrandingV2Response resetMyBranding() {
        User actor = currentUserService.getCurrentUser();
        Dealer dealer = requireAgentDealer();
        DealerBranding existing = dealerBrandingRepository.findById(dealer.getId()).orElse(null);
        if (existing != null) {
            scheduleDeleteAfterCommit(existing.getLoginBgStorageKey());
            scheduleDeleteAfterCommit(existing.getWatermarkStorageKey());
            scheduleDeleteAfterCommit(existing.getAppIconStorageKey());
            dealerBrandingRepository.delete(existing);
        }
        if (auditLogService != null) {
            auditLogService.log(
                    actor.getUsername(),
                    actor.getRole() != null ? actor.getRole().name() : "AGENT",
                    "DEALER_BRANDING_RESET",
                    "DealerBranding",
                    dealer.getId(),
                    dealer.getId(),
                    dealer.getName(),
                    null,
                    "SUCCESS",
                    null,
                    null,
                    "Khôi phục nhận diện mặc định PCUT cho đại lý " + dealer.getCode()
            );
        }
        return toResponse(dealer, null);
    }

    @Override
    @Transactional
    public DealerBrandingV2Response uploadMyAsset(String slot, MultipartFile file) {
        AssetSlot normalizedSlot = AssetSlot.from(slot);
        User actor = currentUserService.getCurrentUser();
        Dealer dealer = requireAgentDealer();
        ValidatedAsset validated = validateAssetImage(file);

        String storageFilename = "branding-" + dealer.getId() + "-" + normalizedSlot.key + "-"
                + UUID.randomUUID() + "." + validated.extension;
        String storedKey = fileStorageService.storeFile(validated.bytes, storageFilename);

        DealerBranding branding = dealerBrandingRepository.findById(dealer.getId())
                .orElseGet(() -> {
                    DealerBranding created = new DealerBranding();
                    created.setDealer(dealer);
                    return created;
                });

        String oldKey = switch (normalizedSlot) {
            case LOGIN_BG -> {
                String prev = branding.getLoginBgStorageKey();
                branding.setLoginBgStorageKey(storedKey);
                branding.setLoginBgFilename(validated.filename);
                branding.setLoginBgContentType(validated.contentType);
                yield prev;
            }
            case WATERMARK -> {
                String prev = branding.getWatermarkStorageKey();
                branding.setWatermarkStorageKey(storedKey);
                branding.setWatermarkFilename(validated.filename);
                branding.setWatermarkContentType(validated.contentType);
                yield prev;
            }
            case APP_ICON -> {
                String prev = branding.getAppIconStorageKey();
                branding.setAppIconStorageKey(storedKey);
                branding.setAppIconFilename(validated.filename);
                branding.setAppIconContentType(validated.contentType);
                yield prev;
            }
        };

        try {
            DealerBranding saved = dealerBrandingRepository.save(branding);
            scheduleDeleteAfterCommit(oldKey);
            if (auditLogService != null) {
                auditLogService.log(
                        actor.getUsername(),
                        actor.getRole() != null ? actor.getRole().name() : "AGENT",
                        "DEALER_BRANDING_ASSET_UPDATED",
                        "DealerBranding",
                        dealer.getId(),
                        dealer.getId(),
                        dealer.getName(),
                        null,
                        "SUCCESS",
                        null,
                        null,
                        "Cập nhật tài nguyên thương hiệu (" + normalizedSlot.key + "): " + validated.filename
                );
            }
            return toResponse(dealer, saved);
        } catch (RuntimeException ex) {
            fileStorageService.deleteFile(storedKey);
            throw ex;
        }
    }

    @Override
    @Transactional
    public DealerBrandingV2Response deleteMyAsset(String slot) {
        AssetSlot normalizedSlot = AssetSlot.from(slot);
        Dealer dealer = requireAgentDealer();
        DealerBranding branding = dealerBrandingRepository.findById(dealer.getId()).orElse(null);
        if (branding == null) {
            return toResponse(dealer, null);
        }

        String oldKey = switch (normalizedSlot) {
            case LOGIN_BG -> {
                String prev = branding.getLoginBgStorageKey();
                branding.setLoginBgStorageKey(null);
                branding.setLoginBgFilename(null);
                branding.setLoginBgContentType(null);
                yield prev;
            }
            case WATERMARK -> {
                String prev = branding.getWatermarkStorageKey();
                branding.setWatermarkStorageKey(null);
                branding.setWatermarkFilename(null);
                branding.setWatermarkContentType(null);
                yield prev;
            }
            case APP_ICON -> {
                String prev = branding.getAppIconStorageKey();
                branding.setAppIconStorageKey(null);
                branding.setAppIconFilename(null);
                branding.setAppIconContentType(null);
                yield prev;
            }
        };

        DealerBranding saved = dealerBrandingRepository.save(branding);
        scheduleDeleteAfterCommit(oldKey);
        return toResponse(dealer, saved);
    }

    @Override
    @Transactional(readOnly = true)
    public BrandingAssetBinary loadMyAsset(String slot) {
        AssetSlot normalizedSlot = AssetSlot.from(slot);
        Dealer dealer = requireAgentDealer();
        DealerBranding branding = dealerBrandingRepository.findById(dealer.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Chưa cấu hình tài nguyên thương hiệu cho slot: " + slot));

        String key;
        String filename;
        String contentType;
        switch (normalizedSlot) {
            case LOGIN_BG -> {
                key = branding.getLoginBgStorageKey();
                filename = branding.getLoginBgFilename();
                contentType = branding.getLoginBgContentType();
            }
            case WATERMARK -> {
                key = branding.getWatermarkStorageKey();
                filename = branding.getWatermarkFilename();
                contentType = branding.getWatermarkContentType();
            }
            case APP_ICON -> {
                key = branding.getAppIconStorageKey();
                filename = branding.getAppIconFilename();
                contentType = branding.getAppIconContentType();
            }
            default -> throw new BadRequestException("Slot tài nguyên không hợp lệ");
        }

        if (!StringUtils.hasText(key)) {
            throw new ResourceNotFoundException("Chưa tải lên hình ảnh cho mục " + normalizedSlot.key);
        }

        byte[] bytes = fileStorageService.loadFileAsBytes(key);
        return new BrandingAssetBinary(
                bytes,
                StringUtils.hasText(contentType) ? contentType : "application/octet-stream",
                StringUtils.hasText(filename) ? filename : normalizedSlot.key + ".png"
        );
    }

    private DealerBrandingV2Response toResponse(Dealer dealer, DealerBranding b) {
        boolean hasLogo = StringUtils.hasText(dealer.getLogoStorageKey());
        return new DealerBrandingV2Response(
                dealer.getId(),
                dealer.getCode(),
                dealer.getName(),
                b != null,
                b != null && StringUtils.hasText(b.getDisplayName()) ? b.getDisplayName() : null,
                b != null ? b.getSlogan() : null,
                b != null ? b.getHotline() : null,
                b != null && StringUtils.hasText(b.getPrimaryColor()) ? b.getPrimaryColor() : "#2563C9",
                b != null ? b.getSecondaryColor() : null,
                b != null && StringUtils.hasText(b.getTheme()) ? b.getTheme() : "system",
                b != null && Boolean.TRUE.equals(b.getAllowWorkerThemeToggle()),
                b == null || b.getShowDealerNameNextToLogo() == null || Boolean.TRUE.equals(b.getShowDealerNameNextToLogo()),
                b == null || b.getProtectScreenCapture() == null || Boolean.TRUE.equals(b.getProtectScreenCapture()),
                b != null ? b.getReceiptFooter() : null,
                b != null && Boolean.TRUE.equals(b.getPrintLogoOnReceipt()),
                b != null && Boolean.TRUE.equals(b.getWatermarkPdf()),
                hasLogo,
                dealer.getLogoVersion() != null ? dealer.getLogoVersion() : 0L,
                dealer.getLogoOriginalFilename(),
                b != null && StringUtils.hasText(b.getLoginBgStorageKey()),
                b != null ? b.getLoginBgFilename() : null,
                b != null && StringUtils.hasText(b.getWatermarkStorageKey()),
                b != null ? b.getWatermarkFilename() : null,
                b != null && StringUtils.hasText(b.getAppIconStorageKey()),
                b != null ? b.getAppIconFilename() : null,
                b != null ? b.getUpdatedAt() : null
        );
    }

    private Dealer requireAgentDealer() {
        if (!currentUserService.isAgent()) {
            throw new ForbiddenException("Chỉ tài khoản Đại lý (AGENT) mới có quyền quản lý nhận diện thương hiệu.", ErrorCodes.FORBIDDEN);
        }
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getDealer() != null && !currentUser.getDealer().isDeleted()) {
            return currentUser.getDealer();
        }
        return dealerRepository.findByAgentUserIdAndDeletedFalse(currentUser.getId())
                .orElseThrow(() -> new ForbiddenException(
                        "Tài khoản đại lý này chưa được liên kết với đại lý nào.",
                        ErrorCodes.DEALER_NOT_LINKED
                ));
    }

    private void scheduleDeleteAfterCommit(String storageKey) {
        if (!StringUtils.hasText(storageKey)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    fileStorageService.deleteFile(storageKey);
                }
            });
        } else {
            fileStorageService.deleteFile(storageKey);
        }
    }

    private ValidatedAsset validateAssetImage(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("Vui lòng chọn file ảnh hợp lệ (không được để trống)");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new PayloadTooLargeException("Kích thước ảnh vượt quá giới hạn tối đa " + (maxFileSizeBytes / (1024 * 1024)) + " MB");
        }
        String cleanFilename = FileUtils.getCleanFilename(file.getOriginalFilename());
        String ext = FileUtils.getFileExtension(cleanFilename).toLowerCase(Locale.ROOT);
        byte[] rawBytes;
        try {
            rawBytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Không thể đọc dữ liệu ảnh tải lên");
        }
        if (rawBytes.length == 0 || rawBytes.length > maxFileSizeBytes) {
            throw new BadRequestException("Kích thước dữ liệu ảnh không hợp lệ");
        }

        switch (ext) {
            case "png" -> {
                if (rawBytes.length < 8
                        || (rawBytes[0] & 0xFF) != 0x89 || rawBytes[1] != 0x50
                        || rawBytes[2] != 0x4E || rawBytes[3] != 0x47) {
                    throw new BadRequestException("Nội dung file không đúng định dạng PNG hợp lệ");
                }
                verifyRasterBounds(rawBytes, "png");
                return new ValidatedAsset(cleanFilename, "png", "image/png", rawBytes);
            }
            case "jpg", "jpeg" -> {
                if (rawBytes.length < 3
                        || (rawBytes[0] & 0xFF) != 0xFF
                        || (rawBytes[1] & 0xFF) != 0xD8
                        || (rawBytes[2] & 0xFF) != 0xFF) {
                    throw new BadRequestException("Nội dung file không đúng định dạng JPEG hợp lệ");
                }
                verifyRasterBounds(rawBytes, "jpeg");
                return new ValidatedAsset(cleanFilename, "jpg", "image/jpeg", rawBytes);
            }
            case "webp" -> {
                if (rawBytes.length < 16
                        || !"RIFF".equals(new String(rawBytes, 0, 4, StandardCharsets.US_ASCII))
                        || !"WEBP".equals(new String(rawBytes, 8, 4, StandardCharsets.US_ASCII))) {
                    throw new BadRequestException("Nội dung file không đúng định dạng WEBP hợp lệ");
                }
                return new ValidatedAsset(cleanFilename, "webp", "image/webp", rawBytes);
            }
            default -> throw new BadRequestException("Chỉ chấp nhận ảnh PNG, JPG/JPEG hoặc WEBP");
        }
    }

    private void verifyRasterBounds(byte[] bytes, String formatName) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (iis == null) {
                throw new BadRequestException("Không thể đọc luồng dữ liệu ảnh");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(formatName);
            if (!readers.hasNext()) {
                throw new BadRequestException("Không hỗ trợ định dạng ảnh: " + formatName);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || (long) w * h > MAX_TOTAL_PIXELS) {
                    throw new BadRequestException("Kích thước ảnh không hợp lệ hoặc vượt quá giới hạn cho phép");
                }
                BufferedImage img = reader.read(0);
                if (img == null) {
                    throw new BadRequestException("File ảnh bị hỏng hoặc không thể giải mã");
                }
            } finally {
                reader.dispose();
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("File ảnh không hợp lệ: " + e.getMessage());
        }
    }

    private static String trimOrNull(String raw, int maxLen) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private record ValidatedAsset(String filename, String extension, String contentType, byte[] bytes) {
    }

    private enum AssetSlot {
        LOGIN_BG("login-bg"),
        WATERMARK("watermark"),
        APP_ICON("app-icon");

        final String key;

        AssetSlot(String key) {
            this.key = key;
        }

        static AssetSlot from(String raw) {
            if (!StringUtils.hasText(raw)) {
                throw new BadRequestException("Thiếu loại tài nguyên hình ảnh");
            }
            String norm = raw.trim().toLowerCase(Locale.ROOT);
            for (AssetSlot slot : values()) {
                if (slot.key.equals(norm)) {
                    return slot;
                }
            }
            throw new BadRequestException("Loại tài nguyên không hợp lệ: " + raw + " (chấp nhận login-bg, watermark, app-icon)");
        }
    }
}
