package tn.bloodlink.donor.dto;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record DonorRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Pattern(regexp = "^\\+?[0-9]{8,15}$", message = "phone must contain 8 to 15 digits, optional leading +")
        String phone,
        @NotBlank @Pattern(regexp = "^(A|B|AB|O)[+-]$", message = "bloodType must be A, B, AB or O followed by + or -")
        String bloodType,
        @PastOrPresent LocalDate lastDonation,
        @Pattern(regexp = "^[0-9]{8}$", message = "cin must be exactly 8 digits")
        String cin,
        @Past LocalDate birthDate) {

    /** Same as before the CIN existed. */
    public DonorRequest(String fullName, String email, String phone, String bloodType, LocalDate lastDonation) {
        this(fullName, email, phone, bloodType, lastDonation, null, null);
    }
}