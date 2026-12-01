package com.healthDekho.backend.repository;

import com.healthDekho.backend.entity.PremiumInstallment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface PremiumInstallmentRepository extends JpaRepository<PremiumInstallment, Long> {

    List<PremiumInstallment> findByPolicyPolicyIdOrderByInstallmentNoAsc(Long policyId);

    List<PremiumInstallment> findByPolicyPolicyIdIn(Collection<Long> policyIds);

    List<PremiumInstallment> findByPolicyPolicyIdAndInstallmentIdIn(Long policyId, Collection<Long> installmentIds);

    /**
     * Policies among {@code policyIds} whose every installment is paid in full (premium + penalty).
     * "Fully paid" is derived like this because the shared schema has no FULLY_PAID policy status.
     */
    @Query("""
            select i.policy.policyId from PremiumInstallment i
            where i.policy.policyId in :policyIds
            group by i.policy.policyId
            having sum(case when coalesce(i.paidAmount, 0) >= i.scheduledAmount + coalesce(i.penaltyAmount, 0)
                            then 0 else 1 end) = 0
            """)
    Set<Long> findFullyPaidPolicyIds(@Param("policyIds") Collection<Long> policyIds);

    default boolean isFullyPaid(Long policyId) {
        return findFullyPaidPolicyIds(List.of(policyId)).contains(policyId);
    }
}
