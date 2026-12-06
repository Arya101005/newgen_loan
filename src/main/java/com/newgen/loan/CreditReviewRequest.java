
package com.newgen.loan;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreditReviewRequest(

        @NotBlank
        @Size(max = 50)
        String reviewerCode,

        @NotBlank
        @Pattern(regexp = "APPROVE|REJECT")
        String decision,

        @NotBlank
        @Size(max = 500)
        String decisionReason

) {}
