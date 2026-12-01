package dev.nosurprise.mortgage.calculator;

/** Исключение при ошибках расчёта. */
public class InvalidCalculationException extends RuntimeException {
    public InvalidCalculationException(String message) {
        super(message);
    }
}