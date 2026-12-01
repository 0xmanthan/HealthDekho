package com.healthDekho.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One product recommended to a customer (table {@code policy_recommendations}). The shared schema has one
 * row per product: the rows of one recommendation request share {@code createdAt}, and their order of
 * insertion (id) is the rank. {@code suitabilityDescription} holds HIGH / MEDIUM / LOW for rows written by this app.
 */
@Entity
@Table(name = "policy_recommendations")
@Getter
@Setter
@NoArgsConstructor
public class PolicyRecommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recommendation_id")
    private Long recommendationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private InsuranceProduct product;

    @Column(name = "customer_goal", length = 500)
    private String customerGoal;

    @Column(name = "customer_age", nullable = false)
    private Integer customerAge;

    @Column(name = "recommendation_reason", nullable = false, columnDefinition = "text")
    private String recommendationReason;

    @Column(name = "suitability_description", columnDefinition = "text")
    private String suitabilityDescription;

    @Column(name = "ai_model", length = 100)
    private String aiModel;

    /** Written by the app so every row of one request carries the same value. */
    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
