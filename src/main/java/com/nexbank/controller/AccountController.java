
package com.nexbank.controller;

import com.nexbank.dto.AccountResponse;
import com.nexbank.dto.CreateAccountRequest;
import com.nexbank.service.AccountService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    // Open a new bank account for the authenticated customer
    @PostMapping
    public ResponseEntity<AccountResponse> openAccount(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateAccountRequest request) {

        Long userId = getAuthenticatedUserId(jwt);

        AccountResponse response = accountService.openAccount(
                userId,
                request
        );

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{accountNumber}")
                .buildAndExpand(response.accountNumber())
                .toUri();

        return ResponseEntity
                .created(location)
                .body(response);
    }

    // Retrieve all accounts belonging to the authenticated customer
    @GetMapping
    public ResponseEntity<List<AccountResponse>> getMyAccounts(
            @AuthenticationPrincipal Jwt jwt) {

        Long userId = getAuthenticatedUserId(jwt);

        return ResponseEntity.ok(
                accountService.getAccountsByUserId(userId)
        );
    }

    // Retrieve a specific account belonging to the authenticated customer
    @GetMapping("/{accountNumber}")
    public ResponseEntity<AccountResponse> getAccountByNumber(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String accountNumber) {

        Long userId = getAuthenticatedUserId(jwt);

        return ResponseEntity.ok(
                accountService.getAccountByNumber(
                        userId,
                        accountNumber
                )
        );
    }

    // Extract customer identity from the validated JWT
    private Long getAuthenticatedUserId(Jwt jwt) {

        Number userId = jwt.getClaim("userId");

        if (userId == null) {
            throw new IllegalStateException(
                    "Authenticated token does not contain a customer ID."
            );
        }

        return userId.longValue();
    }
}
