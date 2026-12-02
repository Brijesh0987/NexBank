
package com.nexbank.exception;

public class AccountNumberGenerationException extends RuntimeException {

    public AccountNumberGenerationException() {
        super("Unable to generate a unique account number. Please try again.");
    }
}
