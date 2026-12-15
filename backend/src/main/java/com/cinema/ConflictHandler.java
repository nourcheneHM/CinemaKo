package com.cinema;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Database constraint and lock failures become 409 instead of 500. */
@RestControllerAdvice
class ConflictHandler {

	@ExceptionHandler
	ProblemDetail constraint(DataIntegrityViolationException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "This conflicts with existing data or is still in use");
	}

	@ExceptionHandler
	ProblemDetail concurrency(ConcurrencyFailureException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Someone else changed this at the same time, try again");
	}

}
