package com.dinodig.evolution;

public record DinoEvolutionProgress(
        DinoEvolutionStage stage,
        long totalActiveSeconds,
        double stageProgress,
        String timeDescription
) {
}