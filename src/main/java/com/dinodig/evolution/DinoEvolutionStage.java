package com.dinodig.evolution;

public enum DinoEvolutionStage {
    EGG("Egg", 0, 600),
    CRACKING("Cracking egg", 600, 1200),
    HATCHING("Hatching", 1200, 1800),
    BABY("Baby dinosaur", 1800, 3600),
    YOUNG("Young dinosaur", 3600, 7200),
    ADULT("Adult dinosaur", 7200, 10800);

    private final String displayName;
    private final long startSeconds;
    private final long endSeconds;

    DinoEvolutionStage(String displayName, long startSeconds, long endSeconds) {
        this.displayName = displayName;
        this.startSeconds = startSeconds;
        this.endSeconds = endSeconds;
    }

    public String displayName() {
        return displayName;
    }

    public long startSeconds() {
        return startSeconds;
    }

    public long endSeconds() {
        return endSeconds;
    }
}