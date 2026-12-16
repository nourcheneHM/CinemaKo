package com.cinema;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Tomcat limits only forms, and everything here is JSON. Runs first, so nothing reads a huge body, logged in or not. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestSizeFilter extends OncePerRequestFilter {

	/** Far above the longest film description or Stripe event. */
	static final int MAX_BYTES = 256 * 1024;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (request.getContentLengthLong() > MAX_BYTES) {
			reject(response, HttpStatus.CONTENT_TOO_LARGE, "This request is too large");
		}
		// Sent in pieces without saying how much will come. Browsers, the Vite proxy and Stripe always say it.
		else if (request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
			reject(response, HttpStatus.LENGTH_REQUIRED, "This request doesn't say how large it is");
		}
		else {
			chain.doFilter(request, response);
		}
	}

	private static void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.getWriter().write("{\"status\":%d,\"detail\":\"%s\"}".formatted(status.value(), detail));
	}

}
