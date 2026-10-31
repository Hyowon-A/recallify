package com.andy.recallify.content.dto;

public record SetDto(String id, String title, boolean isPublic, int count,
                     String type, boolean isOwner, int newC, int learn, int due,
                     Long folderId, String folderTitle, String folderPublicId) {
    public SetDto(String id, String title, boolean isPublic, int count,
                  String type, boolean isOwner, int newC, int learn, int due) {
        this(id, title, isPublic, count, type, isOwner, newC, learn, due, null, null, null);
    }
}
