package com.apiforge.controller;

import com.apiforge.dto.ApiErrorResponse;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
public class RestErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ApiErrorResponse> handleError(HttpServletRequest request) {
        if (request.getDispatcherType() != DispatcherType.ERROR) {
            return errorResponse(HttpStatus.NOT_FOUND, "Resource not found");
        }

        Object statusAttribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int statusCode = statusAttribute instanceof Integer code ? code : HttpStatus.INTERNAL_SERVER_ERROR.value();
        HttpStatus status = HttpStatus.resolve(statusCode);
        if (status == null || !status.isError()) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }

        String message = status == HttpStatus.NOT_FOUND
                ? "Resource not found"
                : status.is4xxClientError()
                ? "The request could not be completed"
                : "An unexpected server error occurred";
        return errorResponse(status, message);
    }

    private ResponseEntity<ApiErrorResponse> errorResponse(HttpStatus status, String message) {
        ApiErrorResponse body = new ApiErrorResponse(
                LocalDateTime.now(), status.value(), status.getReasonPhrase(), message, Map.of());
        return ResponseEntity.status(status).body(body);
    }
}
