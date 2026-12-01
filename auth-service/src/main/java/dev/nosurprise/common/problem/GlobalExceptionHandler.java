package dev.nosurprise.common.problem;

import dev.nosurprise.auth.service.EmailNotVerifiedException;
import dev.nosurprise.auth.service.InvalidCredentialsException;
import dev.nosurprise.auth.service.InvalidRefreshTokenException;
import dev.nosurprise.auth.service.OtpInvalidException;
import dev.nosurprise.auth.service.OtpRateLimitExceededException;
import dev.nosurprise.auth.service.UserBlockedException;
import dev.nosurprise.auth.service.VerifyTokenInvalidException;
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

    @ExceptionHandler(VerifyTokenInvalidException.class)
    ProblemDetail onVerifyTokenInvalid(VerifyTokenInvalidException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VERIFY_TOKEN_INVALID, ex.getMessage());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail onInvalidCredentials(InvalidCredentialsException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, ex.getMessage());
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    ProblemDetail onEmailNotVerified(EmailNotVerifiedException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.EMAIL_NOT_VERIFIED, ex.getMessage());
    }

    @ExceptionHandler(UserBlockedException.class)
    ProblemDetail onUserBlocked(UserBlockedException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.USER_BLOCKED, ex.getMessage());
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    ProblemDetail onInvalidRefreshToken(InvalidRefreshTokenException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_REFRESH_TOKEN, ex.getMessage());
    }

    @ExceptionHandler(OtpInvalidException.class)
    ProblemDetail onOtpInvalid(OtpInvalidException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.OTP_INVALID, ex.getMessage());
    }

    @ExceptionHandler(OtpRateLimitExceededException.class)
    ProblemDetail onOtpRateLimit(OtpRateLimitExceededException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED, ex.getMessage());
    }

    /** A required dependency (User service) is unavailable: fail closed. */
    @ExceptionHandler(DependencyUnavailableException.class)
    ProblemDetail onDependencyUnavailable(DependencyUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DEPENDENCY_UNAVAILABLE, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail onTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getName() + ": invalid value");
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ProblemDetail onMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, ex.getMessage());
    }

    @ExceptionHandler(AsyncRequestNotUsableException.class)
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
