package com.healthDekho.backend.entity;

import com.healthDekho.backend.entity.enums.PaymentMethod;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Immutable payment transaction (table {@code premium_payments}); Hibernate never issues UPDATEs for it.
 * The amount received is stored split into {@code premium_paid} and {@code penalty_paid} (the late penalty
 * applied with this payment); {@link #getAmountPaid()} is their sum.
 */
@Entity
@Immutable
@Table(name = "premium_payments")
@Getter
@Setter
@NoArgsConstructor
public class PremiumPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Long paymentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "installment_id", nullable = false)
    private PremiumInstallment installment;

    @Column(name = "receipt_number", nullable = false, length = 50)
    private String receiptNumber;

    @Column(name = "transaction_reference", unique = true, length = 100)
    private String transactionReference;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "premium_paid", nullable = false, precision = 15, scale = 2)
    private BigDecimal premiumPaid;

    @Column(name = "penalty_paid", precision = 15, scale = 2)
    private BigDecimal penaltyPaid = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 30)
    private PaymentMethod paymentMethod;

    /** Set by the database default. */
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public BigDecimal getPenaltyAmount() {
        return penaltyPaid != null ? penaltyPaid : BigDecimal.ZERO;
    }

    /** Premium and penalty together, as the customer paid it. */
    public BigDecimal getAmountPaid() {
        return premiumPaid.add(getPenaltyAmount());
    }
}
