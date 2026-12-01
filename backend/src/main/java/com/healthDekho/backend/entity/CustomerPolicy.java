package com.healthDekho.backend.entity;

import com.healthDekho.backend.entity.enums.PolicyStatus;
import com.healthDekho.backend.entity.enums.PremiumFrequency;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A policy registered by a customer (table {@code customer_policies}), with product terms frozen at registration. */
@Entity
@Table(name = "customer_policies",
        uniqueConstraints = @UniqueConstraint(name = "uk_customer_product",
                columnNames = {"customer_id", "product_id"}))
@Getter
@Setter
@NoArgsConstructor
public class CustomerPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "policy_id")
    private Long policyId;

    @Column(name = "policy_number", nullable = false, unique = true, length = 40)
    private String policyNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private InsuranceProduct product;

    @Column(name = "policy_term_years", nullable = false)
    private Integer termYears;

    @Column(name = "policy_start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "policy_maturity_date", nullable = false)
    private LocalDate maturityDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "premium_frequency", nullable = false, length = 20)
    private PremiumFrequency premiumFrequency;

    @Column(name = "premium_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal premiumAmount;

    @Column(name = "sum_insured", nullable = false, precision = 15, scale = 2)
    private BigDecimal sumInsured;

    @Column(name = "total_premium_payable", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalPremium;

    /** Stored state of cover only (ACTIVE / LAPSED / MATURED). "Fully paid" is derived from the installments. */
    @Enumerated(EnumType.STRING)
    @Column(name = "policy_status", length = 20)
    private PolicyStatus status = PolicyStatus.ACTIVE;

    /** Set by the database default. */
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "policy", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("installmentNo ASC")
    private List<PremiumInstallment> installments = new ArrayList<>();

    public int getTermMonths() {
        return termYears * 12;
    }

    /** An empty status column counts as ACTIVE, like the schema's default. */
    public PolicyStatus getStatus() {
        return status != null ? status : PolicyStatus.ACTIVE;
    }

    public void addInstallment(PremiumInstallment installment) {
        installments.add(installment);
        installment.setPolicy(this);
    }
}
