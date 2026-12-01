package com.healthDekho.backend;

import com.healthDekho.backend.entity.PremiumInstallment;
import com.healthDekho.backend.entity.PremiumPayment;
import com.healthDekho.backend.entity.enums.PaymentStatus;
import com.healthDekho.backend.repository.CustomerPolicyRepository;
import com.healthDekho.backend.repository.PremiumInstallmentRepository;
import com.healthDekho.backend.repository.PremiumPaymentRepository;
import com.healthDekho.backend.support.MutableClock;
import com.healthDekho.backend.support.SharedSeed;
import com.healthDekho.backend.support.TestClockConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static com.healthDekho.backend.support.SharedSeed.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-4 on the shared seed, with a pinned business date so grace periods are deterministic.
 * Amit's HDK-2026-1003: 12 monthly installments of 1500 due from 2026-06-01, grace period one month, nothing paid.
 * Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
@Import(TestClockConfig.class)
class PremiumPaymentIntegrationTest {

    /** #1 is due 2026-06-01, grace until 2026-07-01: not late yet. */
    private static final LocalDate ON_TIME = LocalDate.of(2026, 6, 15);
    /** #1 and #2 are past grace (2026-07-01, 2026-08-01); #3 is due 2026-08-01 with grace until 2026-09-01. */
    private static final LocalDate LATE = LocalDate.of(2026, 8, 15);

    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired CustomerPolicyRepository policies;
    @Autowired PremiumInstallmentRepository installments;
    @Autowired PremiumPaymentRepository payments;

    private String amit;
    private String rahul;

    @BeforeEach
    void login() throws Exception {
        clock.reset(); // tokens are issued at real time so they stay valid
        amit = SharedSeed.tokenFor(mvc, AMIT);
        rahul = SharedSeed.tokenFor(mvc, RAHUL);
        clock.setDate(ON_TIME);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    /** Installment id by number, for the given policy. */
    private long installment(String policyNumber, int number) {
        long policyId = policies.findByPolicyNumberWithDetails(policyNumber).orElseThrow().getPolicyId();
        return installments.findByPolicyPolicyIdOrderByInstallmentNoAsc(policyId).get(number - 1).getInstallmentId();
    }

    private ResultActions pay(String token, String policyNumber, String json) throws Exception {
        return mvc.perform(post("/api/policies/%s/payments".formatted(policyNumber))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private String payBody(String amount, long... installmentIds) {
        String ids = java.util.Arrays.stream(installmentIds).mapToObj(String::valueOf).collect(Collectors.joining(","));
        return "{\"installmentIds\": [%s], \"amountPaid\": %s, \"paymentMethod\": \"UPI\"}".formatted(ids, amount);
    }

    @Test
    void policyDetailsShowTotalsAsOfToday() throws Exception {
        mvc.perform(get("/api/policies/" + AMIT_POLICY).header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Amit Kumar"))
                .andExpect(jsonPath("$.policyName").value("Motor Shield Plan"))
                .andExpect(jsonPath("$.policyType").value("MOTOR"))
                .andExpect(jsonPath("$.termMonths").value(12))
                .andExpect(jsonPath("$.totalPremium").value(18000.00))
                .andExpect(jsonPath("$.totalPaid").value(0))
                .andExpect(jsonPath("$.totalPenalty").value(0))
                .andExpect(jsonPath("$.outstandingAmount").value(18000.00))
                .andExpect(jsonPath("$.installmentsPaid").value(0))
                .andExpect(jsonPath("$.installmentsTotal").value(12))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        clock.setDate(LATE); // #1 and #2 now carry a 10% penalty of 150 each
        mvc.perform(get("/api/policies/" + AMIT_POLICY).header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(jsonPath("$.totalPenalty").value(300.00))
                .andExpect(jsonPath("$.outstandingAmount").value(18300.00));
    }

    @Test
    void otherCustomersPoliciesAreNotFound() throws Exception {
        mvc.perform(get("/api/policies/" + AMIT_POLICY).header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No policy found with that policy number."));
        pay(rahul, AMIT_POLICY, payBody("1500", installment(AMIT_POLICY, 1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void scheduleShowsStatusesAsOfToday() throws Exception {
        clock.setDate(LATE);
        mvc.perform(get("/api/policies/%s/installments".formatted(AMIT_POLICY))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(12)))
                .andExpect(jsonPath("$[0].installmentNo").value(1))
                .andExpect(jsonPath("$[0].period").value("2026-06"))
                .andExpect(jsonPath("$[0].graceEndDate").value("2026-07-01"))
                .andExpect(jsonPath("$[0].paymentStatus").value("OVERDUE"))
                .andExpect(jsonPath("$[0].penaltyAmount").value(150.00))
                .andExpect(jsonPath("$[0].outstandingAmount").value(1650.00))
                .andExpect(jsonPath("$[0].payable").value(true))
                .andExpect(jsonPath("$[1].paymentStatus").value("OVERDUE"))
                .andExpect(jsonPath("$[2].paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$[2].penaltyAmount").value(0));

        // Rahul's seeded #1 and #2 are paid
        mvc.perform(get("/api/policies/%s/installments".formatted(RAHUL_POLICY))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul))
                .andExpect(jsonPath("$[0].paymentStatus").value("PAID"))
                .andExpect(jsonPath("$[0].payable").value(false))
                .andExpect(jsonPath("$[1].paymentStatus").value("PAID"));
    }

    @Test
    void payingMultipleInstallmentsWithPartialLastOne() throws Exception {
        long first = installment(AMIT_POLICY, 1);
        long second = installment(AMIT_POLICY, 2);

        pay(amit, AMIT_POLICY, payBody("2000", second, first))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentDate").value("2026-06-15"))
                .andExpect(jsonPath("$.amountPaid").value(2000))
                .andExpect(jsonPath("$.penaltyApplied").value(0))
                .andExpect(jsonPath("$.receipts", hasSize(2)))
                .andExpect(jsonPath("$.receipts[0].installmentNo").value(1))   // oldest first
                .andExpect(jsonPath("$.receipts[0].amountApplied").value(1500.00))
                .andExpect(jsonPath("$.receipts[0].installmentStatus").value("PAID"))
                .andExpect(jsonPath("$.receipts[0].transactionReference", startsWith("TXN-HD-")))
                .andExpect(jsonPath("$.receipts[1].amountApplied").value(500.00))
                .andExpect(jsonPath("$.receipts[1].installmentOutstanding").value(1000.00))
                .andExpect(jsonPath("$.receipts[1].installmentStatus").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.policyOutstandingAmount").value(16000.00))
                .andExpect(jsonPath("$.policyStatus").value("ACTIVE"));

        // ledger rows: premium and penalty stored separately, receipt number shares the reference's serial
        List<PremiumPayment> rows = payments.findByInstallmentPolicyPolicyIdOrderByPaymentDateAscPaymentIdAsc(
                policies.findByPolicyNumberWithDetails(AMIT_POLICY).orElseThrow().getPolicyId());
        assertThat(rows).hasSize(2);
        assertThat(rows).allSatisfy(p -> {
            assertThat(p.getPaymentDate()).isEqualTo(ON_TIME);
            assertThat(p.getPenaltyAmount()).isEqualByComparingTo("0");
            assertThat(p.getReceiptNumber()).isEqualTo(p.getTransactionReference().replace("TXN-HD-", "REC-HD-"));
        });
        assertThat(rows.get(0).getPremiumPaid()).isEqualByComparingTo("1500.00");
        assertThat(rows.get(1).getPremiumPaid()).isEqualByComparingTo("500.00");

        PremiumInstallment partial = installments.findById(second).orElseThrow();
        assertThat(partial.getPaidAmount()).isEqualByComparingTo("500.00");
        assertThat(partial.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIALLY_PAID);
    }

    @Test
    void latePaymentAppliesTenPercentPenaltyOnce() throws Exception {
        clock.setDate(LATE);
        long first = installment(AMIT_POLICY, 1);

        pay(amit, AMIT_POLICY, payBody("1000", first))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.penaltyApplied").value(150.00))
                .andExpect(jsonPath("$.receipts[0].penaltyAmount").value(150.00))
                .andExpect(jsonPath("$.receipts[0].installmentOutstanding").value(650.00))
                .andExpect(jsonPath("$.receipts[0].installmentStatus").value("OVERDUE"));

        pay(amit, AMIT_POLICY, payBody("650", first))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.penaltyApplied").value(0))
                .andExpect(jsonPath("$.receipts[0].installmentStatus").value("PAID"));

        PremiumInstallment paid = installments.findById(first).orElseThrow();
        assertThat(paid.getPenaltyAmount()).isEqualByComparingTo("150.00");
        assertThat(paid.getPaidAmount()).isEqualByComparingTo("1650.00");

        // first payment: 850 premium + 150 penalty; second: 650 premium
        List<PremiumPayment> rows = payments.findByInstallmentPolicyPolicyIdOrderByPaymentDateAscPaymentIdAsc(
                paid.getPolicy().getPolicyId());
        assertThat(rows).extracting(p -> p.getPremiumPaid().toPlainString(), p -> p.getPenaltyAmount().toPlainString())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("850.00", "150.00"),
                        org.assertj.core.groups.Tuple.tuple("650.00", "0.00"));
    }

    @Test
    void lateAmountMustBeMoreThanThePenalty() throws Exception {
        clock.setDate(LATE);
        pay(amit, AMIT_POLICY, payBody("150", installment(AMIT_POLICY, 1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", startsWith("Installment #1 is past its grace period, so a late penalty of 150.00 applies")));
        assertThat(installments.findById(installment(AMIT_POLICY, 1)).orElseThrow().getPaidAmount()).isZero();
    }

    @Test
    void amountCannotExceedOutstanding() throws Exception {
        pay(amit, AMIT_POLICY, payBody("1500.01", installment(AMIT_POLICY, 1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", startsWith("The amount exceeds the outstanding")));
    }

    @Test
    void paidInstallmentsCannotBePaidAgain() throws Exception {
        pay(rahul, RAHUL_POLICY, payBody("1200", installment(RAHUL_POLICY, 1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Installment #1 is already paid."));
    }

    @Test
    void everySelectedInstallmentMustReceiveSomething() throws Exception {
        pay(amit, AMIT_POLICY, payBody("1500", installment(AMIT_POLICY, 1), installment(AMIT_POLICY, 2)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", startsWith("The amount does not reach installment #2")));
    }

    @Test
    void installmentsMustBelongToThePolicy() throws Exception {
        pay(amit, AMIT_POLICY, payBody("1200", installment(RAHUL_POLICY, 3)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("One or more selected installments do not belong to this policy."));
    }

    @Test
    void requestIsValidated() throws Exception {
        pay(amit, AMIT_POLICY, "{\"installmentIds\": [], \"amountPaid\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.installmentIds").value("Select at least one installment"))
                .andExpect(jsonPath("$.fieldErrors.amountPaid").value("Amount must be greater than zero"))
                .andExpect(jsonPath("$.fieldErrors.paymentMethod").value("Select a payment method"));
        long first = installment(AMIT_POLICY, 1);
        pay(amit, AMIT_POLICY, payBody("100", first, first))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Each installment can be selected only once."));
    }

    @Test
    void policyIsFullyPaidOnlyWhenEveryInstallmentIs() throws Exception {
        long policyId = policies.findByPolicyNumberWithDetails(AMIT_POLICY).orElseThrow().getPolicyId();
        long[] all = installments.findByPolicyPolicyIdOrderByInstallmentNoAsc(policyId).stream()
                .mapToLong(PremiumInstallment::getInstallmentId).toArray();
        long[] allButLast = java.util.Arrays.copyOf(all, all.length - 1);

        pay(amit, AMIT_POLICY, payBody("16500", allButLast))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.policyStatus").value("ACTIVE"));
        pay(amit, AMIT_POLICY, payBody("1500", all[all.length - 1]))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.policyOutstandingAmount").value(0))
                .andExpect(jsonPath("$.policyStatus").value("FULLY_PAID"));

        // derived, not stored: the shared schema only allows ACTIVE / LAPSED / MATURED
        assertThat(jdbc.queryForObject("select policy_status from customer_policies where policy_id = ?",
                String.class, policyId)).isEqualTo("ACTIVE");
        mvc.perform(get("/api/policies/" + AMIT_POLICY).header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(jsonPath("$.status").value("FULLY_PAID"))
                .andExpect(jsonPath("$.installmentsPaid").value(12));
        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(jsonPath("$[0].status").value("FULLY_PAID"));
        pay(amit, AMIT_POLICY, payBody("1", all[0]))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("This policy is already fully paid."));
    }

    @Test
    void lapsedPoliciesDoNotAcceptPayments() throws Exception {
        jdbc.update("update customer_policies set policy_status = 'LAPSED' where policy_number = ?", AMIT_POLICY);

        mvc.perform(get("/api/policies/" + AMIT_POLICY).header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(jsonPath("$.status").value("LAPSED"));
        mvc.perform(get("/api/policies/%s/installments".formatted(AMIT_POLICY))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + amit))
                .andExpect(jsonPath("$[0].payable").value(false));
        pay(amit, AMIT_POLICY, payBody("1500", installment(AMIT_POLICY, 1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Payments are not accepted for a lapsed policy."));
    }

    @Test
    void historyShowsSeededLatePaymentWithItsPenalty() throws Exception {
        clock.reset();
        String priya = SharedSeed.tokenFor(mvc, PRIYA);
        mvc.perform(get("/api/policies/%s/payments".formatted(PRIYA_POLICY))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + priya))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].transactionReference").value("TXN-1003"))
                .andExpect(jsonPath("$[0].installmentNo").value(1))
                .andExpect(jsonPath("$[0].paymentDate").value("2026-04-10"))
                .andExpect(jsonPath("$[0].amountPaid").value(935.00))
                .andExpect(jsonPath("$[0].penaltyAmount").value(85.00))
                .andExpect(jsonPath("$[0].paymentMethod").value("UPI"));
    }
}
