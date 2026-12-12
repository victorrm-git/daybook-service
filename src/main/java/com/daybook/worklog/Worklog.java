package com.daybook.worklog;

/** "Done & learned" entry of a day. */
public record Worklog(String done, String learned) {

    public boolean blank() {
        return (done == null || done.isBlank()) && (learned == null || learned.isBlank());
    }
}
