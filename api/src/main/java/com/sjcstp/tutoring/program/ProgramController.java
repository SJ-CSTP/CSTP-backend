package com.sjcstp.tutoring.program;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class ProgramController {
    private final ProgramService programs;

    @GetMapping("/api/programs")
    @SecurityRequirements
    List<ProgramResponse> programs() {
        return programs.current();
    }
}
