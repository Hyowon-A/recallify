package com.andy.recallify.content.dto;

public record FolderDto(Long id, String publicId, String title, boolean isPublic, int mcqSetCount, int flashSetCount) {
}
