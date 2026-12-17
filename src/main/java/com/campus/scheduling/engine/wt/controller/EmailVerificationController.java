package com.campus.scheduling.engine.wt.controller;

import org.springframework.mail.MailException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campus.scheduling.common.exception.ApiException;
import com.campus.scheduling.common.exception.ErrorCode;
import com.campus.scheduling.common.response.ApiResponse;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.service.EmailVerificationService;
import com.campus.scheduling.engine.wt.service.VerificationEmailSender;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/v1")
public class EmailVerificationController {

    private final EmailVerificationService verificationService;
    private final VerificationEmailSender emailSender;
    private final UserDataService userDataService;

    public EmailVerificationController(EmailVerificationService verificationService,
                                       VerificationEmailSender emailSender, UserDataService userDataService) {
        this.verificationService = verificationService;
        this.emailSender = emailSender;
        this.userDataService = userDataService;
    }

    @GetMapping("/email-verification")
    public ApiResponse<Boolean> status(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(userDataService.getById(principal.id()).hasVerifiedInstitutionalEmail());
    }

    @PostMapping("/email-verification/request")
    public ApiResponse<Boolean> request(@AuthenticationPrincipal AuthenticatedUser principal) {
        var verification = verificationService.issueToken(principal.id());
        try {
            emailSender.sendVerificationEmail(verification);
        } catch (MailException ex) {
            throw new ApiException(ErrorCode.MAIL_UNAVAILABLE,
                    "Verification email could not be sent. Please try again later.", ex);
        }
        return ApiResponse.ok(true);
    }

    @PostMapping("/auth/verify-email")
    public ApiResponse<Boolean> confirm(@Valid @RequestBody Confirmation request) {
        verificationService.verifyEmail(request.token());
        return ApiResponse.ok(true);
    }

    public record Confirmation(@NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String token) {}
}
