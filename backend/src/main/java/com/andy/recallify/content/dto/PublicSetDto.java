package com.andy.recallify.content.dto;

public record PublicSetDto(Long id, String title, boolean isPublic, int count,
                           String type, boolean isOwner) {
}
