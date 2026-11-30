package dev.nosurprise.kyc;

/** Содержимое фото паспорта для админа. */
public record KycContent(byte[] bytes, String contentType) {
}
