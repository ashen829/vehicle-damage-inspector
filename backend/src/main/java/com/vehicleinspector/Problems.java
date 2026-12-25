package com.vehicleinspector;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into one format, RFC 9457. The message of an exception can hold SQL or personal
 * data, so it goes neither into the answer nor into the log.
 */
@RestControllerAdvice
class Problems extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(Problems.class);

    /** Errors that Spring already gives a status, such as a missing page or a wrong value. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return status.is5xxServerError()
                ? failure(e, status.value())
                : ResponseEntity.status(status)
                        .headers(headers)
                        .body(problem(status.value(), code(status.value())));
    }

    @ExceptionHandler
    ResponseEntity<Object> notLoggedIn(AuthenticationException e) {
        return loginNeeded(e instanceof OAuth2AuthenticationException);
    }

    /** The check against forged requests refuses only those without a login token. */
    @ExceptionHandler
    ResponseEntity<Object> withoutToken(CsrfException e) {
        return loginNeeded(false);
    }

    private static ResponseEntity<Object> loginNeeded(boolean sent) {
        return ResponseEntity.status(401)
                .header("WWW-Authenticate", sent ? "Bearer error=\"invalid_token\"" : "Bearer")
                .body(problem(401, sent ? "token_invalid" : "token_missing"));
    }

    /** Keycloak's keys cannot be read, so nobody can say whether the token is good. */
    @ExceptionHandler
    ResponseEntity<Object> loginServiceUnreachable(AuthenticationServiceException e) {
        return failure(e, 503);
    }

    @ExceptionHandler
    ResponseEntity<Object> notAllowed(AccessDeniedException e) {
        return ResponseEntity.status(403).body(problem(403, code(403)));
    }

    @ExceptionHandler
    ResponseEntity<Object> unexpected(Exception e) {
        return failure(e, 500);
    }

    private static ResponseEntity<Object> failure(Exception e, int status) {
        ProblemDetail problem = problem(status, code(status));
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
        LOG.error(
                "{}: {} caused by {} at {}",
                problem.getInstance(),
                e.getClass().getName(),
                cause.getClass().getName(),
                Stream.of(e.getStackTrace())
                        .filter(line -> line.getClassName().startsWith("com.vehicleinspector"))
                        .findFirst()
                        .map(StackTraceElement::toString)
                        .orElse("unknown"));
        return ResponseEntity.status(status).body(problem);
    }

    private static ProblemDetail problem(int status, String code) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        // Finds the log line. Spring would fill in the path, which can hold personal data.
        problem.setInstance(URI.create("urn:uuid:" + UUID.randomUUID()));
        problem.setProperty("code", code);
        return problem;
    }

    /** Clients rely on these words. Only add new ones. */
    private static String code(int status) {
        return switch (status) {
            case 403 -> "not_allowed";
            case 404 -> "not_found";
            case 405 -> "method_not_allowed";
            case 406 -> "not_acceptable";
            case 413 -> "too_large";
            case 415 -> "unsupported_media_type";
            case 503 -> "unavailable";
            default -> status < 500 ? "invalid_request" : "internal_error";
        };
    }

    /** Errors found before a request reaches Spring's own handling, such as a malformed path. */
    @RestController
    static class Fallback implements ErrorController {

        @RequestMapping("/error")
        ResponseEntity<Object> error(HttpServletRequest request) {
            Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
            // Without a status, someone just opened this address.
            int known = status instanceof Integer number ? number : 404;
            return ResponseEntity.status(known).body(problem(known, code(known)));
        }
    }
}
