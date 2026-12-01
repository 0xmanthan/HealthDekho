package com.healthDekho.backend.repository;

import com.healthDekho.backend.entity.PolicyRecommendation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PolicyRecommendationRepository extends JpaRepository<PolicyRecommendation, Long> {

    Optional<PolicyRecommendation> findByRecommendationIdAndCustomerCustomerId(Long recommendationId, Long customerId);

    /** All of a customer's recommendation rows, newest request first, each request's rows in rank order. */
    @Query("""
            select r from PolicyRecommendation r
            join fetch r.product
            where r.customer.customerId = :customerId
            order by r.createdAt desc nulls last, r.recommendationId asc
            """)
    List<PolicyRecommendation> findByCustomerNewestFirst(@Param("customerId") Long customerId);
}
