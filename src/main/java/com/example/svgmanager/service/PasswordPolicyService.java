package com.example.svgmanager.service;

import com.example.svgmanager.entity.Role;

/**
 * Centralized Role-Based Password Policy validator.
 * Password requirements depend on the TARGET account role:
 * - ADMIN: strict complexity (8+ chars, uppercase, lowercase, digit, special char, not common/weak, not username).
 * - AGENT / USER: simplified usability policy (8+ chars, optional mixed/letters/digits, rejects blank, common/leaked/trivial, or username match).
 */
public interface PasswordPolicyService {

    /**
     * Validates a password against the policy of {@code targetRole}.
     * Never logs or mutates the password characters (caller should apply trimPassword/trimOptionalPassword beforehand).
     *
     * @param password       normalized password (trimmed at edges only)
     * @param targetRole     role of the account receiving this password (defaults to strict ADMIN if null for safety)
     * @param targetUsername username of the target account (optional)
     * @param fieldName      target request field name for field-level BadRequestException reporting
     */
    void validatePassword(String password, Role targetRole, String targetUsername, String fieldName);
}
