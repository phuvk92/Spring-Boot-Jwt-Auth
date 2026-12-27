package com.example.svgmanager.service;

import com.example.svgmanager.entity.Role;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.service.impl.PasswordPolicyServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PasswordPolicyService Unit Tests (Role-Based)")
class PasswordPolicyServiceImplTest {

    private final PasswordPolicyService service = new PasswordPolicyServiceImpl();

    @Test
    @DisplayName("USER & AGENT accept simplified >=8 char passwords (letters only, digits only, or mixed)")
    void userAndAgent_acceptSimplifiedPasswords() {
        assertThatCode(() -> service.validatePassword("xuongfilm", Role.USER, "tho_01", "password"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validatePassword("09051234", Role.USER, "tho_01", "password"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validatePassword("pcut2026", Role.USER, "tho_01", "password"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validatePassword("dealer99", Role.AGENT, "agent_01", "agentPassword"))
                .doesNotThrowAnyException();
        // Long passphrase (>32 chars) without arbitrary max cap
        assertThatCode(() -> service.validatePassword("xuong dan phim danang rat de nho 2026", Role.USER, "tho_01", "password"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("USER & AGENT reject empty, <8 chars, common/leaked, sequential, repeated, and username-matching passwords")
    void userAndAgent_rejectWeakPasswords() {
        assertThatThrownBy(() -> service.validatePassword("   ", Role.USER, "tho_01", "password"))
                .isInstanceOf(BadRequestException.class)
                .extracting(e -> ((BadRequestException) e).getCode())
                .isEqualTo(ErrorCodes.PASSWORD_REQUIRED);

        assertThatThrownBy(() -> service.validatePassword("1234567", Role.USER, "tho_01", "password"))
                .isInstanceOf(BadRequestException.class)
                .extracting(e -> ((BadRequestException) e).getCode())
                .isEqualTo(ErrorCodes.PASSWORD_TOO_SHORT);

        for (String common : new String[]{"12345678", "password", "password123", "qwerty123", "87654321", "aaaaaaaa", "11111111", "abcdefgh"}) {
            assertThatThrownBy(() -> service.validatePassword(common, Role.USER, "tho_01", "password"))
                    .isInstanceOf(BadRequestException.class)
                    .extracting(e -> ((BadRequestException) e).getCode())
                    .isEqualTo(ErrorCodes.PASSWORD_COMMON_OR_WEAK);
        }

        assertThatThrownBy(() -> service.validatePassword("Tho_Cat_01", Role.AGENT, "tho_cat_01", "agentPassword"))
                .isInstanceOf(BadRequestException.class)
                .extracting(e -> ((BadRequestException) e).getCode())
                .isEqualTo(ErrorCodes.PASSWORD_SAME_AS_USERNAME);
    }

    @Test
    @DisplayName("ADMIN enforces strict complexity (upper, lower, digit, special, >=8) and blocks username/common")
    void admin_enforcesStrictPolicy() {
        assertThatCode(() -> service.validatePassword("AdminPass123!", Role.ADMIN, "admin_user", "password"))
                .doesNotThrowAnyException();

        for (String weakForAdmin : new String[]{"pcut2026", "adminpass1", "ADMINPASS1!", "AdminPass!", "Ab1!sho"}) {
            assertThatThrownBy(() -> service.validatePassword(weakForAdmin, Role.ADMIN, "admin_user", "password"))
                    .isInstanceOf(BadRequestException.class)
                    .extracting(e -> {
                        BadRequestException bre = (BadRequestException) e;
                        assertThat(bre.getField()).isEqualTo("password");
                        return bre.getCode();
                    })
                    .isEqualTo(ErrorCodes.PASSWORD_ADMIN_POLICY_VIOLATION);
        }
    }
}
