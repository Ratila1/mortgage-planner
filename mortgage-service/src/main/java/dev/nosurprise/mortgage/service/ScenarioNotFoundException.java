package dev.nosurprise.mortgage.service;

/** Сценарий не найден. */
public class ScenarioNotFoundException extends RuntimeException {
    public ScenarioNotFoundException(String message) {
        super(message);
    }
}