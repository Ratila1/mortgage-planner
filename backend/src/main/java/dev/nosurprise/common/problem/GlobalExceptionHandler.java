package dev.nosurprise.common.problem;

import dev.nosurprise.calculator.InvalidCalculationException;
import dev.nosurprise.calc.service.CalcNotFoundException;
import dev.nosurprise.offer.OfferNotFoundException;
import dev.nosurprise.scenario.InvalidOfferException;
import dev.nosurprise.scenario.InvalidRequestException;
import dev.nosurprise.pdf.PdfNotFoundException;
import dev.nosurprise.pdf.PdfNotReadyException;
import dev.nosurprise.notification.NotificationNotFoundException;
import dev.nosurprise.scenario.ScenarioNotFoundException;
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
 * IllegalArgumentException is deliberately not mapped: unexpected exceptions become
 * 500 INTERNAL_ERROR, calculation rules throw InvalidCalculationException and DTO input is validated.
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

    @ExceptionHandler(InvalidCalculationException.class)
    ProblemDetail onInvalidCalculation(InvalidCalculationException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_CALC_PARAMS, ex.getMessage());
    }

    @ExceptionHandler(CalcNotFoundException.class)
    ProblemDetail onCalcNotFound(CalcNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.CALC_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(OfferNotFoundException.class)
    ProblemDetail onOfferNotFound(OfferNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.OFFER_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ScenarioNotFoundException.class)
    ProblemDetail onScenarioNotFound(ScenarioNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.SCENARIO_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    ProblemDetail onNotificationNotFound(NotificationNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.NOTIFICATION_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(PdfNotReadyException.class)
    ProblemDetail onPdfNotReady(PdfNotReadyException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.PDF_NOT_READY, ex.getMessage());
    }

    @ExceptionHandler(PdfNotFoundException.class)
    ProblemDetail onPdfNotFound(PdfNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.PDF_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(InvalidOfferException.class)
    ProblemDetail onInvalidOffer(InvalidOfferException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_OFFER, ex.getMessage());
    }

    @ExceptionHandler(InvalidRequestException.class)
    ProblemDetail onInvalidRequest(InvalidRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, ex.getMessage());
    }

    /** A valid token points to a user who cannot act (blocked, or gone): 403 USER_BLOCKED. */
    @ExceptionHandler(dev.nosurprise.common.account.UserBlockedException.class)
    ProblemDetail onUserBlocked(RuntimeException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.USER_BLOCKED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.common.account.ProfileIncompleteException.class)
    ProblemDetail onProfileIncomplete(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.PROFILE_INCOMPLETE, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.common.account.PhoneNotVerifiedException.class)
    ProblemDetail onPhoneNotVerified(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.PHONE_NOT_VERIFIED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.common.account.KycRequiredException.class)
    ProblemDetail onKycRequired(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.KYC_REQUIRED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.common.kyc.KycNotFoundException.class)
    ProblemDetail onKycNotFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.KYC_NOT_FOUND, ex.getMessage());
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

    /** The SMS service is unreachable or returned an error: no code was issued, retry is possible. */
    @ExceptionHandler(dev.nosurprise.smsclient.SmsClientException.class)
    ProblemDetail onSmsDelivery(RuntimeException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ErrorCode.SMS_DELIVERY_FAILED, "SMS could not be sent, try again later");
    }

    /** The User service is unavailable: fail closed instead of acting on incomplete data. */
    @ExceptionHandler(DependencyUnavailableException.class)
    ProblemDetail onDependencyUnavailable(DependencyUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DEPENDENCY_UNAVAILABLE, ex.getMessage());
    }

    /** Invalid path-variable / query-parameter type (for example a non-UUID id) → 400, not 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail onTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getName() + ": invalid value");
    }

    // --- микрозаймы (MICROLOANS.md §4.6) ---

    @ExceptionHandler(dev.nosurprise.loan.type.LoanTypeNotFoundException.class)
    ProblemDetail onLoanTypeNotFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.LOAN_TYPE_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.type.LoanTypeInactiveException.class)
    ProblemDetail onLoanTypeInactive(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.LOAN_TYPE_INACTIVE, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.type.InvalidLoanTypeException.class)
    ProblemDetail onInvalidLoanType(RuntimeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.calc.LoanParamsOutOfRangeException.class)
    ProblemDetail onLoanParams(RuntimeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.LOAN_PARAMS_OUT_OF_RANGE, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.application.LoanApplicationNotFoundException.class)
    ProblemDetail onLoanApplicationNotFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.LOAN_APPLICATION_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.application.ActiveApplicationExistsException.class)
    ProblemDetail onActiveApplicationExists(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.ACTIVE_APPLICATION_EXISTS, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.application.InvalidStatusTransitionException.class)
    ProblemDetail onInvalidTransition(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.INVALID_STATUS_TRANSITION, ex.getMessage());
    }

    /** An explicit version check and @Version give the same answer. */
    @ExceptionHandler({dev.nosurprise.loan.ConcurrentModificationException.class,
            org.springframework.orm.ObjectOptimisticLockingFailureException.class})
    ProblemDetail onConcurrentModification(Exception ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.CONCURRENT_MODIFICATION,
                "record was modified by someone else, reload and try again");
    }

    @ExceptionHandler(dev.nosurprise.loan.application.OfferExpiredException.class)
    ProblemDetail onOfferExpired(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.OFFER_EXPIRED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.application.SelfDecisionForbiddenException.class)
    ProblemDetail onSelfDecision(RuntimeException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.SELF_DECISION_FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.application.ScoringRequiredException.class)
    ProblemDetail onScoringRequired(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.SCORING_REQUIRED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.application.InvalidPaidDateException.class)
    ProblemDetail onInvalidPaidDate(RuntimeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage());
    }

    @ExceptionHandler(dev.nosurprise.loan.contract.DocumentNotFoundException.class)
    ProblemDetail onDocumentNotFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.DOCUMENT_NOT_FOUND, ex.getMessage());
    }

    /** Wrong HTTP method (for example GET on POST-only /api/auth/refresh) — 405, not 500. */
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ProblemDetail onMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, ex.getMessage());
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
