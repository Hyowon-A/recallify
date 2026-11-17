package com.andy.recallify.content.controller;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.dto.McqDto;
import com.andy.recallify.content.dto.ReviewRequest;
import com.andy.recallify.content.service.McqService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path="api/mcq")
public class McqController {
    private final McqService mcqService;
    private final ContentSetLookupApi setLookup;

    public McqController(McqService mcqService, ContentSetLookupApi setLookup) {
        this.mcqService = mcqService;
        this.setLookup = setLookup;
    }

    @PostMapping(value = "/generate-from-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> generateMcqsFromPdf(
            @RequestParam("setId") String id,
            @RequestParam("count") Long count,
            @RequestParam("level") String level,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal Long userId
    ) throws Exception {
        mcqService.generateAndSaveMcqsFromPdf(setLookup.resolveId(id), file, count, level, userId);
        return ResponseEntity.ok(Map.of("setId", id));
    }

    @GetMapping("/get/{setId}")
    public List<McqDto> getMcqs(@PathVariable String setId, @AuthenticationPrincipal Long userId) {
        return mcqService.getMcqs(setLookup.resolveId(setId), userId);
    }

    @PostMapping("/SRS/update/{id}")
    public ResponseEntity<?> updateMcqSRS(@RequestBody ReviewRequest request, @PathVariable Long id, @AuthenticationPrincipal Long userId) {
        mcqService.updateMcqSRS(id, request.grade(), userId);
        return ResponseEntity.ok().build();
    }
}
