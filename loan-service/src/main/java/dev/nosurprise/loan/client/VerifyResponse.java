package dev.nosurprise.loan.client;

public record VerifyResponse(boolean verified, String reason) {
}
