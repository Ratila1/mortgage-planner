package dev.nosurprise.loan.client;

import jakarta.validation.constraints.NotBlank;

public record CodeRequest(@NotBlank String code) {
}
