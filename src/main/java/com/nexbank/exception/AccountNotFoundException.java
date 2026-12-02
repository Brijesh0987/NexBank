
package com.nexbank.exception;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException() {
        super("The requested bank account was not found.");
    }
}
