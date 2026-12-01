package com.healthDekho.backend.service;

import com.healthDekho.backend.config.AuthProperties;
import com.healthDekho.backend.config.SecurityProperties;
import com.healthDekho.backend.dto.auth.CustomerProfileResponse;
import com.healthDekho.backend.dto.auth.LoginRequest;
import com.healthDekho.backend.dto.auth.LoginResponse;
import com.healthDekho.backend.entity.Customer;
import com.healthDekho.backend.exception.ResourceNotFoundException;
import com.healthDekho.backend.repository.CustomerRepository;
import com.healthDekho.backend.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String ISSUER = "healthdekho";

    private final CustomerRepository customerRepository;
    private final JwtEncoder jwtEncoder;
    private final SecurityProperties securityProperties;
    private final AuthProperties authProperties;
    private final Clock clock;

    /**
     * Shared-password login: the email must belong to a customer (or be a configured staff email) and the
     * password must equal the shared password. Both failures throw the same BadCredentialsException.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim();
        // Look the email up even when the password is wrong, so both failures take the same path.
        Optional<Customer> customer = customerRepository.findByEmailIgnoreCase(email);
        Optional<String> staffEmail = customer.isPresent() ? Optional.empty() : authProperties.staffEmail(email);
        if (!sharedPasswordMatches(request.password()) || (customer.isEmpty() && staffEmail.isEmpty())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        Instant now = clock.instant();
        Instant expiresAt = now.plus(securityProperties.tokenValidity());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(expiresAt);
        CustomerProfileResponse profile;
        if (customer.isPresent()) {
            Customer c = customer.get();
            claims.subject(c.getEmail())
                    .claim(CurrentCustomer.CUSTOMER_ID_CLAIM, c.getCustomerId())
                    .claim("scope", CustomerProfileResponse.CUSTOMER);
            profile = CustomerProfileResponse.from(c);
        } else {
            claims.subject(staffEmail.get()).claim("scope", CustomerProfileResponse.STAFF);
            profile = CustomerProfileResponse.staff(staffEmail.get());
        }
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();

        return new LoginResponse(token, "Bearer", expiresAt, profile);
    }

    @Transactional(readOnly = true)
    public CustomerProfileResponse profile(CurrentCustomer currentCustomer) {
        if (currentCustomer.isStaff()) {
            return CustomerProfileResponse.staff(currentCustomer.email());
        }
        return customerRepository.findById(currentCustomer.id())
                .map(CustomerProfileResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    }

    /** Constant-time comparison, so response time does not reveal how much of the password was right. */
    private boolean sharedPasswordMatches(String given) {
        byte[] expected = authProperties.sharedPassword().getBytes(StandardCharsets.UTF_8);
        byte[] actual = (given == null ? "" : given).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }
}
