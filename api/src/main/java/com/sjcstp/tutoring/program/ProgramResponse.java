package com.sjcstp.tutoring.program;

import java.util.List;

public record ProgramResponse(
        ProgramType program, String label, List<Track> tracks, List<Item> checklist, boolean requiresTuteeEvaluation) {

    public record Track(TrackType track, int minSessions, int minMinutesPerSession, int minTotalMinutes, int minOfflineSessions) {
        public static Track from(ProgramTrack t) {
            return new Track(t.getTrack(), t.getMinSessions(), t.getMinMinutesPerSession(), t.getMinTotalMinutes(), t.getMinOfflineSessions());
        }
    }

    public record Item(ChecklistKey key, String label) {}

    static ProgramResponse from(Program p) {
        return new ProgramResponse(
                p.getProgram(), p.getLabel(),
                p.getTracks().stream().map(Track::from).toList(),
                p.getChecklist().stream().map(c -> new Item(c.getItemKey(), c.getLabel())).toList(),
                p.isRequiresTuteeEvaluation());
    }
}
