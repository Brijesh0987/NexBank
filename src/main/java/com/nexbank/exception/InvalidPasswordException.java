
package com.nexbank.exception;

public class InvalidPasswordException extends RuntimeException {

    public InvalidPasswordException() {
        super("Password exceeds the maximum supported length of 72 UTF-8 bytes.");
    }
}
