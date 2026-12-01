package com.healthDekho.backend.service;

import com.healthDekho.backend.dto.policy.PolicySummaryResponse;
import com.healthDekho.backend.dto.product.AvailableProductResponse;
import com.healthDekho.backend.entity.CustomerPolicy;
import com.healthDekho.backend.repository.CustomerPolicyRepository;
import com.healthDekho.backend.repository.InsuranceProductRepository;
import com.healthDekho.backend.repository.PremiumInstallmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/** FR-1: the logged-in customer's policies, and the active products they have not registered yet. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private final CustomerPolicyRepository policyRepository;
    private final InsuranceProductRepository productRepository;
    private final PremiumInstallmentRepository installmentRepository;

    public List<PolicySummaryResponse> policiesOf(long customerId) {
        List<CustomerPolicy> policies = policyRepository.findByCustomerIdWithProduct(customerId);
        if (policies.isEmpty()) return List.of();
        Set<Long> fullyPaid = installmentRepository.findFullyPaidPolicyIds(
                policies.stream().map(CustomerPolicy::getPolicyId).toList());
        return policies.stream()
                .map(p -> PolicySummaryResponse.from(p, fullyPaid.contains(p.getPolicyId())))
                .toList();
    }

    public List<AvailableProductResponse> availableProductsFor(long customerId) {
        return productRepository.findAvailableForCustomer(customerId).stream()
                .map(AvailableProductResponse::from)
                .toList();
    }
}
