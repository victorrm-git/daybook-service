package com.daybook.projects;

import java.time.Instant;

/** A comment on a project. Ids are ULIDs, so they sort by creation time. */
public record ProjectComment(String id, String projectId, String text, Instant createdAt) {
}
