package dev.nosurprise.common.problem;

import dev.nosurprise.identity.AccountNotFoundException;
import dev.nosurprise.identity.InvalidCredentialsException;
import dev.nosurprise.identity.SelfBlockForbiddenException;
import dev.nosurprise.identity.UserBlockedException;
import dev.nosurprise.identity.UserNotFoundException;
import org.apache.catalina.connector.ClientAbortException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * RFC 7807 (ProblemDetail) with a {@code code} field, uniform across the platform.
 * Unexpected exceptions are logged with a stack trace and mapped to 500 INTERNAL_ERROR.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail onValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .distinct()
                .sorted()
                .reduce((a, b) -> a + "; " + b)
                .orElse("invalid request");
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, detail);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail onUnreadableBody(HttpMessageNotReadableException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST_BODY, "malformed request body");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ProblemDetail onMissingParameter(MissingServletRequestParameterException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                ex.getParameterName() + ": parameter is required");
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail onInvalidCredentials(InvalidCredentialsException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, ex.getMessage());
    }

    /** A valid token points to an account that no longer exists: 401, details are not revealed. */
    @ExceptionHandler(UserNotFoundException.class)
    ProblemDetail onUserNotFound(UserNotFoundException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, ex.getMessage());
    }

    @ExceptionHandler(InvalidPrincipalException.class)
    ProblemDetail onInvalidPrincipal(InvalidPrincipalException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, ex.getMessage());
    }

    /** Admin action on an unknown account: 404 USER_NOT_FOUND. */
    @ExceptionHandler(AccountNotFoundException.class)
    ProblemDetail onAccountNotFound(AccountNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.USER_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(UserBlockedException.class)
    ProblemDetail onUserBlocked(UserBlockedException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.USER_BLOCKED, ex.getMessage());
    }

    @ExceptionHandler(SelfBlockForbiddenException.class)
    ProblemDetail onSelfBlock(SelfBlockForbiddenException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.SELF_BLOCK_FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.profile.ProfileIncompleteException.class)
    ProblemDetail onProfileIncomplete(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.PROFILE_INCOMPLETE, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.profile.PhoneNotVerifiedException.class)
    ProblemDetail onPhoneNotVerified(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.PHONE_NOT_VERIFIED, ex.getMessage());
    }

    /** Телефон не удалось привести к E.164: 400, как и прочая валидация формы. */
    @ExceptionHandler(dev.nosurprise.profile.InvalidPhoneException.class)
    ProblemDetail onInvalidPhone(RuntimeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage());
    }

    /** Several profiles share the phone; lookup must not silently pick one of them. */
    @ExceptionHandler(dev.nosurprise.profile.AmbiguousPhoneException.class)
    ProblemDetail onAmbiguousPhone(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.AMBIGUOUS_PHONE, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.common.otp.CodeInvalidException.class)
    ProblemDetail onCodeInvalid(RuntimeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.OTP_INVALID, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.common.otp.CodeCooldownException.class)
    ProblemDetail onCodeCooldown(RuntimeException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED, ex.getMessage());
    }

    /** The SMS service refused by its own per-phone limit. */
    @ExceptionHandler(dev.nosurprise.smsclient.SmsClientRateLimitedException.class)
    ProblemDetail onSmsClientRateLimited(RuntimeException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED,
                "SMS was requested too recently, try again in a minute");
    }

    /** The SMS service is unreachable or returned an error: no code was issued, the request can be retried. */
    @ExceptionHandler(dev.nosurprise.smsclient.SmsClientException.class)
    ProblemDetail onSmsDelivery(RuntimeException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ErrorCode.SMS_DELIVERY_FAILED, "SMS could not be sent, try again later");
    }

    @ExceptionHandler(dev.nosurprise.kyc.KycRequiredException.class)
    ProblemDetail onKycRequired(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.KYC_REQUIRED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.kyc.KycNotFoundException.class)
    ProblemDetail onKycNotFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.KYC_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.kyc.FileTooLargeException.class)
    ProblemDetail onFileTooLarge(RuntimeException ex) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE, ex.getMessage());
    }

    /** The multipart limit fires before the controller: same error code as the service check. */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ProblemDetail onMaxUploadSize(Exception ex) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE, "file is too large");
    }

    @ExceptionHandler(dev.nosurprise.kyc.UnsupportedFileTypeException.class)
    ProblemDetail onUnsupportedFile(RuntimeException ex) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_FILE_TYPE, ex.getMessage());
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    ProblemDetail onMissingPart(Exception ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "file: part is required");
    }

    /** Invalid path-variable / query-parameter type (for example a non-UUID id) → 400, not 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail onTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getName() + ": invalid value");
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ProblemDetail onMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, ex.getMessage());
    }

    /** A required dependency is unavailable: fail closed. */
    @ExceptionHandler(DependencyUnavailableException.class)
    ProblemDetail onDependencyUnavailable(DependencyUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DEPENDENCY_UNAVAILABLE, ex.getMessage());
    }

    /** The client closed the connection while the response was being written; not a server error. */
    @ExceptionHandler({ClientAbortException.class, AsyncRequestNotUsableException.class})
    void onClientAbort(Exception ex) {
        log.debug("client aborted the response", ex);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail onNotFound(NoResourceFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "not found");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail onUnexpected(Exception ex) {
        log.error("unexpected error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "unexpected error");
    }

    private ProblemDetail problem(HttpStatus status, ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code.name());
        return problem;
    }
}
