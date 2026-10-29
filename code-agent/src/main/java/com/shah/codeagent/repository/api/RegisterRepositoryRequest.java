package com.shah.codeagent.repository.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRepositoryRequest(
        @NotBlank @Size(max = 500) String url,
        @Size(max = 100) String scanScheduleCron,
        Boolean active) {
}
