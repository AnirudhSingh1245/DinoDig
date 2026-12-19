package com.dinodig.evolution;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DinoEvolutionEngineTest {

    private final DinoEvolutionEngine engine = new DinoEvolutionEngine();

    @Test
    void startsAsEgg() {
        assertEquals(DinoEvolutionStage.EGG, engine.calculate(0).stage());
    }

    @Test
    void startsCrackingAtTenMinutes() {
        assertEquals(DinoEvolutionStage.CRACKING, engine.calculate(600).stage());
    }

    @Test
    void startsHatchingAtTwentyMinutes() {
        assertEquals(DinoEvolutionStage.HATCHING, engine.calculate(1200).stage());
    }

    @Test
    void becomesBabyAtThirtyMinutes() {
        assertEquals(DinoEvolutionStage.BABY, engine.calculate(1800).stage());
    }

    @Test
    void becomesYoungAtOneHour() {
        assertEquals(DinoEvolutionStage.YOUNG, engine.calculate(3600).stage());
    }

    @Test
    void becomesAdultAtTwoHours() {
        DinoEvolutionProgress result = engine.calculate(7200);
        assertEquals(DinoEvolutionStage.ADULT, result.stage());
        assertEquals(0.0, result.stageProgress(), 0.001);
    }

    @Test
    void adultIsHalfGrownAtTwoAndHalfHours() {
        DinoEvolutionProgress result = engine.calculate(9000);
        assertEquals(DinoEvolutionStage.ADULT, result.stage());
        assertEquals(0.5, result.stageProgress(), 0.001);
    }

    @Test
    void adultIsFullyGrownAtThreeHours() {
        DinoEvolutionProgress result = engine.calculate(10800);
        assertEquals(DinoEvolutionStage.ADULT, result.stage());
        assertEquals(1.0, result.stageProgress(), 0.001);
    }

    @Test
    void remainsFullyGrownAfterThreeHours() {
        assertEquals(1.0, engine.calculate(15000).stageProgress(), 0.001);
    }

    @Test
    void rejectsNegativeActiveTime() {
        assertThrows(
                IllegalArgumentException.class,
                () -> engine.calculate(-1)
        );
    }
}