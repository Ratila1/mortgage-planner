package dev.nosurprise.loan.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Six-digit one-time code from SMS used for signature confirmation. */
public record CodeRequest(@NotBlank @Pattern(regexp = "^\\d{6}$") String code) {
}
