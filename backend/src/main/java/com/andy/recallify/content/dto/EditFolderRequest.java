package com.andy.recallify.content.dto;

public record EditFolderRequest(Long folderId, String title, Boolean isPublic) {
}
