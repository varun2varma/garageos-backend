package com.garageos.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterRequest {

    @NotBlank(message = "First name is required.")
    private String firstName;

    @NotBlank(message = "Last name is required.")
    private String lastName;

    @NotBlank(message = "Mobile number is required.")
    @Pattern(
            regexp = "^[6-9]\\d{9}$",
            message = "Invalid mobile number."
    )
    private String mobile;

    @NotBlank(message = "Email is required.")
    @Email(message = "Invalid email.")
    private String email;

    @NotBlank(message = "Username is required.")
    @Size(min = 4, max = 50)
    private String username;

    @NotBlank(message = "Password is required.")
    @Size(min = 8, max = 100)
    private String password;

    /**
     * SMS OTP sent to {@code mobile} via POST /otp/send (purpose USER_REGISTRATION).
     * Required only while OTP verification is enabled (otp.enabled).
     */
    @Pattern(regexp = "^$|^[0-9]{4,8}$", message = "Invalid OTP.")
    private String otp;

    /**
     * What the person is signing up as. CUSTOMER (the default, also when absent): the account is created with the
     * CUSTOMER role in the same transaction, linked to any customer record a garage already made for this mobile, so
     * public sign-up never leaves a role-less account. BUSINESS (about to register a garage) and STAFF (about to join a
     * garage) keep the plain USER role; creating the garage or the owner's approval adds the real role.
     */
    @Pattern(regexp = "^$|^(CUSTOMER|BUSINESS|STAFF)$", message = "Invalid account type.")
    private String accountType;

}