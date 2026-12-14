package com.lab.controller;

import lombok.RequiredArgsConstructor;
import com.lab.service.ImportService;
import com.lab.service.ImportService.ImportPage;
import com.lab.service.ImportService.ImportResult;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports")
@RequiredArgsConstructor
public class ImportController {
    private final ImportService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> upload(Principal principal, @RequestParam("file") MultipartFile file) {
        var submission = service.run(principal.getName(), file);
        var result = submission.result();
        var status = switch (result.status()) {
            case SUCCESS -> HttpStatus.CREATED;
            case FAILED -> submission.internalFailure() ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.BAD_REQUEST;
            case PROCESSING -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(result);
    }

    @GetMapping
    public ImportPage list(HttpServletRequest request, @RequestParam(value = "page", defaultValue = "0") int page) {
        return service.list(request.getUserPrincipal().getName(), request.isUserInRole("ADMIN"), page);
    }

    @GetMapping("/{id}")
    public ImportResult get(HttpServletRequest request, @PathVariable("id") long id) {
        return service.find(id, request.getUserPrincipal().getName(), request.isUserInRole("ADMIN"));
    }
}
