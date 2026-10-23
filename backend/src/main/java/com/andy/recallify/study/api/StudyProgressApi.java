package com.andy.recallify.study.api;

import java.util.List;
import java.util.Map;

public interface StudyProgressApi {
    void initialize(StudyKind kind, List<Long> ids);
    Map<Long, StudyItemProgress> progress(StudyKind kind, List<Long> ids);
    /** Applies a review to the stored SRS state; callers never supply interval, ease or repetitions. */
    void review(StudyKind kind, Long id, int grade);
    void delete(StudyKind kind, List<Long> ids);
    void deleteSet(Long setId, List<Long> mcqIds, List<Long> flashcardIds);
}
