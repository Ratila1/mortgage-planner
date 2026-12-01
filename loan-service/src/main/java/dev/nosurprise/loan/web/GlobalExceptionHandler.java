package dev.nosurprise.loan.web;

import dev.nosurprise.common.ErrorCode;
import dev.nosurprise.common.Problems;
import dev.nosurprise.loan.application.ActiveApplicationExistsException;
import dev.nosurprise.loan.application.InvalidPaidDateException;
import dev.nosurprise.loan.application.InvalidStatusTransitionException;
import dev.nosurprise.loan.application.LoanApplicationNotFoundException;
import dev.nosurprise.loan.application.OfferExpiredException;
import dev.nosurprise.loan.application.ScoringRequiredException;
import dev.nosurprise.loan.application.SelfDecisionForbiddenException;
import dev.nosurprise.loan.calc.LoanParamsOutOfRangeException;
import dev.nosurprise.loan.client.CodeInvalidException;
import dev.nosurprise.loan.client.PhoneNotVerifiedException;
import dev.nosurprise.loan.client.ProfileIncompleteException;
import dev.nosurprise.loan.client.UserBlockedException;
import dev.nosurprise.loan.contract.DocumentNotFoundException;
import dev.nosurprise.loan.type.InvalidLoanTypeException;
import dev.nosurprise.loan.type.LoanTypeInactiveException;
import dev.nosurprise.loan.type.LoanTypeNotFoundException;
import dev.nosurprise.loan.ConcurrentModificationException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/** RFC 7807 ProblemDetail с {@code code} для всех доменных исключений loan-service. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private final Problems problems;

    public GlobalExceptionHandler(Problems problems) {
        this.problems = problems;
    }

    @ExceptionHandler(LoanApplicationNotFoundException.class)
    ProblemDetail notFound(LoanApplicationNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.LOAN_APPLICATION_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(LoanTypeNotFoundException.class)
    ProblemDetail loanTypeNotFound(LoanTypeNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.LOAN_TYPE_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    ProblemDetail documentNotFound(DocumentNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.DOCUMENT_NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ActiveApplicationExistsException.class)
    ProblemDetail activeExists(ActiveApplicationExistsException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.ACTIVE_APPLICATION_EXISTS, ex.getMessage());
    }

    @ExceptionHandler(InvalidStatusTransitionException.class)
    ProblemDetail invalidTransition(InvalidStatusTransitionException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.INVALID_STATUS_TRANSITION, ex.getMessage());
    }

    @ExceptionHandler(OfferExpiredException.class)
    ProblemDetail offerExpired(OfferExpiredException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.OFFER_EXPIRED, ex.getMessage());
    }

    @ExceptionHandler(ScoringRequiredException.class)
    ProblemDetail scoringRequired(ScoringRequiredException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.SCORING_REQUIRED, ex.getMessage());
    }

    @ExceptionHandler(LoanTypeInactiveException.class)
    ProblemDetail loanTypeInactive(LoanTypeInactiveException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.LOAN_TYPE_INACTIVE, ex.getMessage());
    }

    @ExceptionHandler(ConcurrentModificationException.class)
    ProblemDetail concurrentModification(ConcurrentModificationException ex) {
        return problem(HttpStatus.CONFLICT, ErrorCode.CONCURRENT_MODIFICATION, ex.getMessage());
    }

    @ExceptionHandler(SelfDecisionForbiddenException.class)
    ProblemDetail selfDecisionForbidden(SelfDecisionForbiddenException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.SELF_DECISION_FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(PhoneNotVerifiedException.class)
    ProblemDetail phoneNotVerified(PhoneNotVerifiedException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.PHONE_NOT_VERIFIED, ex.getMessage());
    }

    @ExceptionHandler(ProfileIncompleteException.class)
    ProblemDetail profileIncomplete(ProfileIncompleteException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.PROFILE_INCOMPLETE, ex.getMessage());
    }

    @ExceptionHandler(UserBlockedException.class)
    ProblemDetail userBlocked(UserBlockedException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.USER_BLOCKED, ex.getMessage());
    }

    @ExceptionHandler(LoanParamsOutOfRangeException.class)
    ProblemDetail paramsOutOfRange(LoanParamsOutOfRangeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.LOAN_PARAMS_OUT_OF_RANGE, ex.getMessage());
    }

    @ExceptionHandler(InvalidLoanTypeException.class)
    ProblemDetail invalidLoanType(InvalidLoanTypeException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage());
    }

    @ExceptionHandler(InvalidPaidDateException.class)
    ProblemDetail invalidPaidDate(InvalidPaidDateException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage());
    }

    @ExceptionHandler(CodeInvalidException.class)
    ProblemDetail codeInvalid(CodeInvalidException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .distinct().sorted().collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                detail.isEmpty() ? "invalid request" : detail);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail constraint(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .distinct().sorted().collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                detail.isEmpty() ? "invalid request" : detail);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail typeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                (ex.getName() != null ? ex.getName() : "parameter") + " has invalid value");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail notFound(NoResourceFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "resource not found");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "unexpected error");
    }

    private ProblemDetail problem(HttpStatus status, ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status,
                detail == null ? status.getReasonPhrase() : detail);
        problem.setProperty("code", code.name());
        return problem;
    }
}
