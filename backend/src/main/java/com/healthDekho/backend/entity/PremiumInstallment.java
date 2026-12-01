package com.healthDekho.backend.entity;

import com.healthDekho.backend.entity.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** One scheduled premium of a policy (table {@code premium_installments}). */
@Entity
@Table(name = "premium_installments",
        uniqueConstraints = @UniqueConstraint(name = "uk_policy_installment",
                columnNames = {"policy_id", "installment_number"}))
@Getter
@Setter
@NoArgsConstructor
public class PremiumInstallment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "installment_id")
    private Long installmentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_id", nullable = false)
    private CustomerPolicy policy;

    @Column(name = "installment_number", nullable = false)
    private Integer installmentNo;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "grace_period_end_date", nullable = false)
    private LocalDate graceEndDate;

    @Column(name = "premium_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal scheduledAmount;

    /** Late penalty applied to this installment (0 unless paid after the grace period). */
    @Column(name = "penalty_amount", precision = 15, scale = 2)
    private BigDecimal penaltyAmount = BigDecimal.ZERO;

    /** Everything paid against this installment, penalty included. */
    @Column(name = "amount_paid", precision = 15, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;

    @OneToMany(mappedBy = "installment")
    @OrderBy("paymentDate ASC, paymentId ASC")
    private List<PremiumPayment> payments = new ArrayList<>();

    // The shared schema allows NULL in these columns; treat it as the column default.

    public BigDecimal getPenaltyAmount() {
        return penaltyAmount != null ? penaltyAmount : BigDecimal.ZERO;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount != null ? paidAmount : BigDecimal.ZERO;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus != null ? paymentStatus : PaymentStatus.PENDING;
    }

    /** Scheduled amount + penalty - already paid. */
    public BigDecimal outstandingAmount() {
        return scheduledAmount.add(getPenaltyAmount()).subtract(getPaidAmount());
    }
}
