package com.healthDekho.backend.entity;

import com.healthDekho.backend.entity.enums.PolicyType;
import com.healthDekho.backend.entity.enums.PremiumFrequency;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Master catalog entry (table {@code insurance_products}). Customer policies copy these terms at registration.
 * The shared schema stores the term in years; the rest of the app works in months via {@link #getTermMonths()}.
 */
@Entity
@Table(name = "insurance_products")
@Getter
@Setter
@NoArgsConstructor
public class InsuranceProduct {

    /** Column defaults of the shared schema, used when a row leaves these columns empty. */
    static final int DEFAULT_MIN_ENTRY_AGE = 18;
    static final int DEFAULT_MAX_ENTRY_AGE = 65;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "product_id")
    private Long productId;

    @Column(name = "product_code", nullable = false, unique = true, length = 30)
    private String productCode;

    @Column(name = "policy_name", nullable = false, length = 150)
    private String policyName;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_type", nullable = false, length = 50)
    private PolicyType policyType;

    @Column(name = "policy_term_years", nullable = false)
    private Integer termYears;

    @Enumerated(EnumType.STRING)
    @Column(name = "premium_frequency", nullable = false, length = 20)
    private PremiumFrequency premiumFrequency;

    @Column(name = "premium_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal premiumAmount;

    @Column(name = "sum_insured", nullable = false, precision = 15, scale = 2)
    private BigDecimal sumInsured;

    @Column(name = "min_entry_age")
    private Integer minEntryAge;

    @Column(name = "max_entry_age")
    private Integer maxEntryAge;

    @Column(name = "active")
    private Boolean active = Boolean.TRUE;

    public int getTermMonths() {
        return termYears * 12;
    }

    public int getMinEntryAge() {
        return minEntryAge != null ? minEntryAge : DEFAULT_MIN_ENTRY_AGE;
    }

    public int getMaxEntryAge() {
        return maxEntryAge != null ? maxEntryAge : DEFAULT_MAX_ENTRY_AGE;
    }

    /** An empty {@code active} column counts as active, like the schema's default. */
    public boolean isActive() {
        return active == null || active;
    }

    public boolean acceptsEntryAge(int age) {
        return age >= getMinEntryAge() && age <= getMaxEntryAge();
    }
}
