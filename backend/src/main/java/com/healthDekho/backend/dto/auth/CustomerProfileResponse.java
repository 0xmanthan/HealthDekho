package com.healthDekho.backend.dto.auth;

import com.healthDekho.backend.entity.Customer;

import java.time.LocalDate;

/**
 * The logged-in user. {@code role} is CUSTOMER or STAFF; staff have no customer row, so their
 * customerId, dateOfBirth and phone are null.
 */
public record CustomerProfileResponse(
        Long customerId,
        String fullName,
        String email,
        LocalDate dateOfBirth,
        String phone,
        String role) {

    public static final String CUSTOMER = "CUSTOMER";
    public static final String STAFF = "STAFF";
    static final String STAFF_NAME = "HealthDekho Staff";

    public static CustomerProfileResponse from(Customer c) {
        return new CustomerProfileResponse(c.getCustomerId(), c.getFullName(), c.getEmail(), c.getDateOfBirth(),
                c.getPhone(), CUSTOMER);
    }

    public static CustomerProfileResponse staff(String email) {
        return new CustomerProfileResponse(null, STAFF_NAME, email, null, null, STAFF);
    }
}
