package com.healthDekho.backend.entity.enums;

/**
 * Policy status as shown to customers. FULLY_PAID is not stored (the shared schema has no such value):
 * it is derived when every installment of an ACTIVE policy is paid.
 */
public enum PolicyDisplayStatus {
    ACTIVE, FULLY_PAID, LAPSED, MATURED;

    public static PolicyDisplayStatus of(PolicyStatus stored, boolean allInstallmentsPaid) {
        return switch (stored) {
            case LAPSED -> LAPSED;
            case MATURED -> MATURED;
            case ACTIVE -> allInstallmentsPaid ? FULLY_PAID : ACTIVE;
        };
    }
}
