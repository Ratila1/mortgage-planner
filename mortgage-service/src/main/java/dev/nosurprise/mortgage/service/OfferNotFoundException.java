package dev.nosurprise.mortgage.service;

/** Оффер не найден. */
public class OfferNotFoundException extends RuntimeException {
    public OfferNotFoundException(String message) {
        super(message);
    }
}