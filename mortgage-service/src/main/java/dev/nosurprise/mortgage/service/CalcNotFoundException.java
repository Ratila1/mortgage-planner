package dev.nosurprise.mortgage.service;

/** Расчёт не найден. */
public class CalcNotFoundException extends RuntimeException {
    public CalcNotFoundException(String message) {
        super(message);
    }
}