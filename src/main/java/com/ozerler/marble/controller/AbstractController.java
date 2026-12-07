package com.ozerler.marble.controller;

import java.util.Objects;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.model.response.BackEndResponse;
import com.ozerler.marble.model.response.ServiceStatus;
import com.ozerler.marble.model.response.Status;

/**
 * Base abstract controller providing shared MVC attributes, flash-message helpers,
 * redirect builders, and standardized {@link BackEndResponse} builders across all controllers.
 */
public abstract class AbstractController {

    protected static final String FLASH_SUCCESS = "successMessage";
    protected static final String FLASH_ERROR = "errorMessage";
    protected static final String ATTR_ACTIVE_NAV = "activeNav";
    private static final String REDIRECT_PREFIX = "redirect:";

    protected void addSuccessMessage(RedirectAttributes redirectAttributes, String message) {
        if (redirectAttributes != null && message != null && !message.isBlank()) {
            redirectAttributes.addFlashAttribute(FLASH_SUCCESS, message);
        }
    }

    protected void addErrorMessage(RedirectAttributes redirectAttributes, String message) {
        if (redirectAttributes != null && message != null && !message.isBlank()) {
            redirectAttributes.addFlashAttribute(FLASH_ERROR, message);
        }
    }

    protected void setActiveNav(Model model, String activeNav) {
        if (model != null && activeNav != null) {
            model.addAttribute(ATTR_ACTIVE_NAV, activeNav);
        }
    }

    protected String redirectTo(String path) {
        if (path == null || path.isBlank()) {
            return REDIRECT_PREFIX + "/";
        }
        if (path.startsWith(REDIRECT_PREFIX)) {
            return path;
        }
        return REDIRECT_PREFIX + path;
    }

    protected BackEndResponse buildFatalResponse(BackEndResponse ber, ServiceStatus serviceStatus, Status status,
                                                 String action, String code) {
        if (ber == null) {
            ber = new BackEndResponse();
        }
        if (serviceStatus == null) {
            serviceStatus = new ServiceStatus();
        }
        if (status == null) {
            status = new Status();
        }
        serviceStatus.setHttpStatus(HttpStatus.BAD_REQUEST);
        status.setMessage("A serious error occurred in " + action);
        status.setErrorCode(Objects.requireNonNullElse(code, Constants.ERR_FATAL));
        status.addError("Request failed");
        serviceStatus.setStatus(status);
        ber.setServiceStatus(serviceStatus);
        return ber;
    }

    protected BackEndResponse buildFailureResponse(BackEndResponse ber, ServiceStatus serviceStatus, Status status,
                                                   String action, String code, HttpStatus httpStatus) {
        if (ber == null) {
            ber = new BackEndResponse();
        }
        if (serviceStatus == null) {
            serviceStatus = new ServiceStatus();
        }
        if (status == null) {
            status = new Status();
        }
        serviceStatus.setHttpStatus(Objects.requireNonNullElse(httpStatus, HttpStatus.BAD_REQUEST));
        status.setMessage("A serious error occurred in " + action);
        status.setErrorCode(Objects.requireNonNullElse(code, Constants.ERR_BAD_REQUEST));
        status.addError("Request failed");
        serviceStatus.setStatus(status);
        ber.setServiceStatus(serviceStatus);
        return ber;
    }

    protected BackEndResponse buildSuccessResponse(BackEndResponse ber, ServiceStatus serviceStatus, Status status,
                                                   Object data, String message) {
        if (ber == null) {
            ber = new BackEndResponse();
        }
        if (serviceStatus == null) {
            serviceStatus = new ServiceStatus();
        }
        if (status == null) {
            status = new Status();
        }
        status.setErrorCode(Constants.NO_ERR);
        status.setMessage(Objects.requireNonNullElse(message, "Operation successful"));
        serviceStatus.setHttpStatus(HttpStatus.OK);
        serviceStatus.setStatus(status);

        HttpHeaders responseHeaders = new HttpHeaders();
        ResponseEntity<?> resp = new ResponseEntity<>(data, responseHeaders, HttpStatus.OK);

        ber.setResponse(resp);
        ber.setServiceStatus(serviceStatus);
        return ber;
    }

    protected BackEndResponse buildSuccessResponse(Object data, String message) {
        return buildSuccessResponse(new BackEndResponse(), new ServiceStatus(), new Status(), data, message);
    }
}
