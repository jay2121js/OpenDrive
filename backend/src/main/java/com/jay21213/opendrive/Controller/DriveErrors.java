package com.jay21213.opendrive.Controller;

import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class DriveErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail invalid(ResponseStatusException e) {
        return ProblemDetail.forStatusAndDetail(e.getStatusCode(),
                e.getReason() == null ? "Action unavailable for this item" : e.getReason());
    }

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail database() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,"Storage unavailable. Retry later.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.PAYLOAD_TOO_LARGE,"File exceeds upload limit");
    }
}
