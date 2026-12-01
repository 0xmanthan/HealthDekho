package com.healthDekho.backend;

import com.healthDekho.backend.entity.CustomerPolicy;
import com.healthDekho.backend.entity.InsuranceProduct;
import com.healthDekho.backend.entity.PremiumInstallment;
import com.healthDekho.backend.entity.PremiumPayment;
import com.healthDekho.backend.entity.enums.PolicyStatus;
import com.healthDekho.backend.entity.enums.PolicyType;
import com.healthDekho.backend.entity.enums.PremiumFrequency;
import com.healthDekho.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.healthDekho.backend.support.SharedSeed.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The shared team schema (schema.sql) and seed (data.sql) on the test database: Hibernate validates the
 * entity mapping at startup, these tests check the mapping reads the seed correctly.
 */
@SpringBootTest
@ActiveProfiles({"dev", "test"})
class SharedSchemaIntegrationTest {

    private static final List<String> TABLES = List.of("customers", "insurance_products", "customer_policies",
            "premium_installments", "premium_payments", "policy_recommendations", "insurance_claims");

    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired CustomerRepository customers;
    @Autowired InsuranceProductRepository products;
    @Autowired CustomerPolicyRepository policies;
    @Autowired PremiumInstallmentRepository installments;
    @Autowired PremiumPaymentRepository payments;

    private Map<String, Long> rowCounts() {
        return TABLES.stream().collect(java.util.stream.Collectors.toMap(
                t -> t, t -> jdbc.queryForObject("select count(*) from " + t, Long.class)));
    }

    @Test
    void seedIsLoaded() {
        Map<String, Long> counts = rowCounts();
        assertThat(counts.get("customers")).isEqualTo(5);
        assertThat(counts.get("insurance_products")).isEqualTo(4);
        assertThat(counts.get("customer_policies")).isEqualTo(3);
        assertThat(counts.get("premium_installments")).isEqualTo(60 + 120 + 12);
        assertThat(counts.get("premium_payments")).isEqualTo(3);
        assertThat(counts.get("policy_recommendations")).isEqualTo(3);
    }

    @Test
    void schemaAndSeedScriptsCanRunAgainWithoutChangingAnything() {
        Map<String, Long> before = rowCounts();
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql"), new ClassPathResource("data.sql"))
                .execute(dataSource);
        assertThat(rowCounts()).isEqualTo(before);
    }

    @Test
    @Transactional
    void productTermsAreReadInYearsAndExposedInMonths() {
        InsuranceProduct motor = products.findByProductCode("MOTOR001").orElseThrow();
        assertThat(motor.getPolicyType()).isEqualTo(PolicyType.MOTOR);
        assertThat(motor.getTermYears()).isEqualTo(1);
        assertThat(motor.getTermMonths()).isEqualTo(12);
        assertThat(motor.getPremiumFrequency()).isEqualTo(PremiumFrequency.MONTHLY);
        assertThat(motor.getMaxEntryAge()).isEqualTo(80);
        assertThat(motor.isActive()).isTrue();
    }

    @Test
    @Transactional
    void emptyOptionalColumnsFallBackToTheSchemaDefaults() {
        jdbc.update("update insurance_products set min_entry_age = null, max_entry_age = null, active = null "
                + "where product_code = 'HEALTH002'");
        InsuranceProduct product = products.findByProductCode("HEALTH002").orElseThrow();
        assertThat(product.getMinEntryAge()).isEqualTo(18);
        assertThat(product.getMaxEntryAge()).isEqualTo(65);
        assertThat(product.isActive()).isTrue();
        assertThat(products.findActiveById(product.getProductId())).isPresent();
    }

    @Test
    @Transactional
    void seededPolicyScheduleAddsUpToTheContractTotal() {
        CustomerPolicy policy = policies.findByPolicyNumberWithDetails(PRIYA_POLICY).orElseThrow();
        assertThat(policy.getCustomer().getEmail()).isEqualTo(PRIYA);
        assertThat(policy.getTermMonths()).isEqualTo(120);
        assertThat(policy.getStatus()).isEqualTo(PolicyStatus.ACTIVE);

        List<PremiumInstallment> schedule = installments.findByPolicyPolicyIdOrderByInstallmentNoAsc(policy.getPolicyId());
        assertThat(schedule).hasSize(120);
        assertThat(schedule.stream().map(PremiumInstallment::getScheduledAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(policy.getTotalPremium());
        PremiumInstallment first = schedule.getFirst();
        assertThat(first.getPaidAmount()).isEqualByComparingTo("935.00");   // premium + penalty
        assertThat(first.getPenaltyAmount()).isEqualByComparingTo("85.00");
        assertThat(first.outstandingAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    @Transactional
    void paymentRowsSplitPremiumAndPenalty() {
        CustomerPolicy policy = policies.findByPolicyNumberWithDetails(PRIYA_POLICY).orElseThrow();
        List<PremiumPayment> history = payments.findByInstallmentPolicyPolicyIdOrderByPaymentDateAscPaymentIdAsc(
                policy.getPolicyId());
        assertThat(history).singleElement().satisfies(p -> {
            assertThat(p.getReceiptNumber()).isEqualTo("REC-1003");
            assertThat(p.getTransactionReference()).isEqualTo("TXN-1003");
            assertThat(p.getPremiumPaid()).isEqualByComparingTo("850.00");
            assertThat(p.getPenaltyAmount()).isEqualByComparingTo("85.00");
            assertThat(p.getAmountPaid()).isEqualByComparingTo("935.00");
        });
    }

    @Test
    @Transactional
    void fullyPaidIsDerivedFromInstallments() {
        CustomerPolicy amit = policies.findByPolicyNumberWithDetails(AMIT_POLICY).orElseThrow();
        assertThat(installments.isFullyPaid(amit.getPolicyId())).isFalse();

        jdbc.update("update premium_installments set amount_paid = premium_amount, payment_status = 'PAID' "
                + "where policy_id = ?", amit.getPolicyId());
        assertThat(installments.isFullyPaid(amit.getPolicyId())).isTrue();
    }

    @Test
    @Transactional
    void availableProductsExcludeTheOnesAlreadyHeld() {
        long rahul = customers.findByEmailIgnoreCase(RAHUL).orElseThrow().getCustomerId();
        assertThat(products.findAvailableForCustomer(rahul)).extracting(InsuranceProduct::getProductCode)
                .containsExactlyInAnyOrder("LIFE001", "MOTOR001", "HEALTH002");
        long neha = customers.findByEmailIgnoreCase(NEHA).orElseThrow().getCustomerId();
        assertThat(products.findAvailableForCustomer(neha)).hasSize(4);
    }
}
