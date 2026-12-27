package com.example.svgmanager.service.impl;

import com.example.svgmanager.entity.Role;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.service.PasswordPolicyService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Default implementation of Role-Based Password Policy enforcement.
 */
@Service
public class PasswordPolicyServiceImpl implements PasswordPolicyService {

    public static final int MIN_LENGTH = 8;

    public static final Pattern ADMIN_PASSWORD_PATTERN = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&#^()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?]).{8,}$"
    );

    private static final Set<String> COMMON_WEAK_PASSWORDS = Set.of(
            "password",
            "password1",
            "password12",
            "password123",
            "password1234",
            "password!",
            "passw0rd",
            "p@ssword",
            "p@ssw0rd",
            "qwertyui",
            "qwertyuiop",
            "qwerty12",
            "qwerty123",
            "qwerty1234",
            "1q2w3e4r",
            "1q2w3e4r5t",
            "1qaz2wsx",
            "asdfghjk",
            "asdfghjkl",
            "zxcvbnm1",
            "zxcvbnm123",
            "admin123",
            "admin1234",
            "administrator",
            "welcome1",
            "welcome123",
            "letmein1",
            "letmein123",
            "iloveyou",
            "iloveyou1",
            "sunshine",
            "princess",
            "football",
            "baseball",
            "dragon12",
            "monkey12",
            "shadow12",
            "master12",
            "superman",
            "trustno1",
            "abc12345",
            "abcd1234",
            "a1234567",
            "qwer1234",
            "1234qwer",
            "matkhau1",
            "matkhau123",
            "matkhau@1",
            "12341234",
            "12312312",
            "11223344",
            "00001111",
            "12345678",
            "123456789",
            "1234567890",
            "87654321",
            "98765432",
            "01234567",
            "09876543"
    );

    @Override
    public void validatePassword(String password, Role targetRole, String targetUsername, String fieldName) {
        String effectiveField = StringUtils.hasText(fieldName) ? fieldName : "password";

        if (!StringUtils.hasText(password)) {
            throw new BadRequestException("Mật khẩu không được để trống", ErrorCodes.PASSWORD_REQUIRED, effectiveField);
        }

        Role effectiveRole = targetRole != null ? targetRole : Role.ADMIN;

        if (effectiveRole == Role.ADMIN) {
            if (!ADMIN_PASSWORD_PATTERN.matcher(password).matches()) {
                throw new BadRequestException(
                        "Mật khẩu tài khoản ADMIN phải có ít nhất 8 ký tự, bao gồm chữ hoa, chữ thường, chữ số và ký tự đặc biệt",
                        ErrorCodes.PASSWORD_ADMIN_POLICY_VIOLATION,
                        effectiveField
                );
            }
        } else {
            if (password.length() < MIN_LENGTH) {
                throw new BadRequestException(
                        "Mật khẩu phải có ít nhất 8 ký tự",
                        ErrorCodes.PASSWORD_TOO_SHORT,
                        effectiveField
                );
            }
        }

        if (StringUtils.hasText(targetUsername) && password.equalsIgnoreCase(targetUsername.trim())) {
            throw new BadRequestException(
                    "Mật khẩu không được trùng với tên đăng nhập",
                    ErrorCodes.PASSWORD_SAME_AS_USERNAME,
                    effectiveField
            );
        }

        if (isCommonOrEasilyGuessed(password)) {
            throw new BadRequestException(
                    "Mật khẩu quá phổ biến hoặc dễ đoán. Vui lòng chọn mật khẩu khác",
                    ErrorCodes.PASSWORD_COMMON_OR_WEAK,
                    effectiveField
            );
        }
    }

    public static boolean isCommonOrEasilyGuessed(String password) {
        if (password == null || password.isEmpty()) {
            return false;
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON_WEAK_PASSWORDS.contains(lower)) {
            return true;
        }
        if (hasSingleRepeatedChar(lower)) {
            return true;
        }
        return isPureSequentialAlphanumeric(lower);
    }

    private static boolean hasSingleRepeatedChar(String s) {
        char first = s.charAt(0);
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) != first) {
                return false;
            }
        }
        return s.length() >= MIN_LENGTH;
    }

    private static boolean isPureSequentialAlphanumeric(String s) {
        if (s.length() < MIN_LENGTH) {
            return false;
        }
        int step = s.charAt(1) - s.charAt(0);
        if (step != 1 && step != -1) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean isAlnum = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z');
            if (!isAlnum) {
                return false;
            }
            if (i > 0 && (c - s.charAt(i - 1)) != step) {
                return false;
            }
        }
        return true;
    }
}
