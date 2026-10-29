package com.shah.codeagent.patch.api;

import com.shah.codeagent.patch.service.PatchPipelineService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/v1/patch-validation-jobs")
public class PatchValidationJobController {
    private final PatchPipelineService service;

    public PatchValidationJobController(PatchPipelineService service) {
        this.service = service;
    }

    @GetMapping("/{jobId}")
    public PatchValidationController.ValidationJobResponse get(@PathVariable String jobId, Authentication authentication) {
        return PatchValidationController.ValidationJobResponse.from(service.getJob(jobId, authentication.getName()));
    }
}
