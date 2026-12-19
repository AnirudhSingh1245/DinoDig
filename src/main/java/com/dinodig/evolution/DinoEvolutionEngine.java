package com.dinodig.evolution;

public final class DinoEvolutionEngine {

    public DinoEvolutionProgress calculate(long totalActiveSeconds) {
        if (totalActiveSeconds < 0) {
            throw new IllegalArgumentException(
                    "Active seconds cannot be negative"
            );
        }

        DinoEvolutionStage stage = findStage(totalActiveSeconds);

        long duration = stage.endSeconds() - stage.startSeconds();
        long elapsed = totalActiveSeconds - stage.startSeconds();

        double progress = Math.min(
                1.0,
                (double) elapsed / duration
        );

        long minutes = totalActiveSeconds / 60;
        String description = minutes < 60
                ? minutes + " minutes of active use"
                : (minutes / 60) + "h " + (minutes % 60)
                    + "m of active use";

        return new DinoEvolutionProgress(
                stage,
                totalActiveSeconds,
                progress,
                description
        );
    }

    private DinoEvolutionStage findStage(long seconds) {
        if (seconds < 600) return DinoEvolutionStage.EGG;
        if (seconds < 1200) return DinoEvolutionStage.CRACKING;
        if (seconds < 1800) return DinoEvolutionStage.HATCHING;
        if (seconds < 3600) return DinoEvolutionStage.BABY;
        if (seconds < 7200) return DinoEvolutionStage.YOUNG;
        return DinoEvolutionStage.ADULT;
    }
}