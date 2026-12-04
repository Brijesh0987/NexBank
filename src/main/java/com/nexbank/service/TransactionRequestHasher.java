
package com.nexbank.service;

import com.nexbank.entity.TransactionType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class TransactionRequestHasher {

    public String hash(
            TransactionType transactionType,
            String sourceAccountNumber,
            String destinationAccountNumber,
            BigDecimal amount,
            String currency,
            String description
    ) {

        if (transactionType == null || amount == null || currency == null) {
            throw new IllegalArgumentException(
                    "Transaction details are required for hashing"
            );
        }

        String normalizedSource =
                sourceAccountNumber == null
                        ? ""
                        : sourceAccountNumber.trim();

        String normalizedDestination =
                destinationAccountNumber == null
                        ? ""
                        : destinationAccountNumber.trim();

        String normalizedAmount =
                amount.setScale(2, RoundingMode.UNNECESSARY)
                        .toPlainString();

        String normalizedDescription =
                description == null
                        ? ""
                        : description.trim();

        String canonicalRequest = String.join("|",
                transactionType.name(),
                normalizedSource,
                normalizedDestination,
                normalizedAmount,
                currency.trim().toUpperCase(),
                normalizedDescription
        );

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hashBytes = digest.digest(
                    canonicalRequest.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hashBytes);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable",
                    exception
            );
        }
    }
}
