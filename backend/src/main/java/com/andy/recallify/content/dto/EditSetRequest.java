package com.andy.recallify.content.dto;

import java.util.List;

public record EditSetRequest(String setId, String title, String type, Boolean isPublic, List<Long> deletedIds) {
}
