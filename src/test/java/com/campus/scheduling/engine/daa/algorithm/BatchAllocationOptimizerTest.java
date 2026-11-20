package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.engine.daa.algorithm.BatchAllocationOptimizer.Item;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import static com.campus.scheduling.support.TestData.iv;

class BatchAllocationOptimizerTest {

    private static Item item(int index, String start, String end, int weight) {
        return new Item(index, iv(start, end), weight);
    }

    @Test
    void emptyInputSelectsNothing() {
        assertThat(BatchAllocationOptimizer.selectBest(List.of())).isEmpty();
    }

    @Test
    void nonOverlappingRequestsAreAllSelected() {
        Set<Integer> selected = BatchAllocationOptimizer.selectBest(List.of(
                item(0, "08:00", "09:00", 10), item(1, "10:00", "11:00", 10), item(2, "12:00", "13:00", 10)));

        assertThat(selected).containsExactly(0, 1, 2);
    }

    @Test
    void adjacentRequestsAreCompatible() {
        Set<Integer> selected = BatchAllocationOptimizer.selectBest(List.of(
                item(0, "10:00", "11:00", 10), item(1, "11:00", "12:00", 10)));

        assertThat(selected).containsExactly(0, 1);
    }

    @Test
    void higherWeightWinsAContestedSlot() {
        Set<Integer> selected = BatchAllocationOptimizer.selectBest(List.of(
                item(0, "10:00", "11:00", 10), item(1, "10:00", "11:00", 30)));

        assertThat(selected).containsExactly(1);
    }

    @Test
    void totalWeightBeatsNumberOfRequests() {
        Set<Integer> selected = BatchAllocationOptimizer.selectBest(List.of(
                item(0, "10:00", "12:00", 50), item(1, "10:00", "11:00", 10), item(2, "11:00", "12:00", 10)));

        assertThat(selected).containsExactly(0);
    }

    @Test
    void moreRequestsWinWhenTotalWeightIsEqual() {
        Set<Integer> selected = BatchAllocationOptimizer.selectBest(List.of(
                item(0, "10:00", "12:00", 20), item(1, "10:00", "11:00", 10), item(2, "11:00", "12:00", 10)));

        assertThat(selected).containsExactly(1, 2);
    }

    @Test
    void earlierSubmissionWinsWhenEverythingElseIsEqual() {
        Set<Integer> selected = BatchAllocationOptimizer.selectBest(List.of(
                item(0, "10:00", "11:00", 10), item(1, "10:00", "11:00", 10)));

        assertThat(selected).containsExactly(0);
    }

    @Test
    void zeroWeightRequestsAreStillSelectedWhenNothingCompetes() {
        assertThat(BatchAllocationOptimizer.selectBest(List.of(item(0, "10:00", "11:00", 0))))
                .containsExactly(0);
    }

    @Test
    void rejectsNegativeWeightsAndOversizedBatches() {
        assertThatThrownBy(() -> new Item(0, iv("10:00", "11:00"), -1))
                .isInstanceOf(IllegalArgumentException.class);

        List<Item> tooMany = new ArrayList<>();
        for (int i = 0; i <= BatchAllocationOptimizer.MAX_ITEMS; i++) {
            tooMany.add(item(i, "10:00", "11:00", 1));
        }
        assertThatThrownBy(() -> BatchAllocationOptimizer.selectBest(tooMany))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void matchesAnExhaustiveSearchOnRandomInstances() {
        Random random = new Random(20261102L);
        for (int round = 0; round < 300; round++) {
            int count = 1 + random.nextInt(9);
            List<Item> items = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int startHour = 6 + random.nextInt(10);
                int hours = 1 + random.nextInt(3);
                items.add(new Item(i,
                        new TimeInterval(LocalTime.of(startHour, 0), LocalTime.of(startHour + hours, 0)),
                        random.nextInt(51)));
            }

            Set<Integer> selected = BatchAllocationOptimizer.selectBest(items);
            List<Item> chosen = items.stream().filter(it -> selected.contains(it.index())).toList();

            for (int a = 0; a < chosen.size(); a++) {
                for (int b = a + 1; b < chosen.size(); b++) {
                    assertThat(IntervalConflictDetector.overlaps(chosen.get(a).interval(), chosen.get(b).interval()))
                            .as("round %d: items %d and %d overlap", round, chosen.get(a).index(), chosen.get(b).index())
                            .isFalse();
                }
            }
            long chosenWeight = chosen.stream().mapToLong(Item::weight).sum();
            assertThat(chosenWeight).as("round %d total weight", round).isEqualTo(bestWeight(items));
        }
    }

    /** Maximum total weight over every conflict-free subset (exponential; only for tiny inputs). */
    private static long bestWeight(List<Item> items) {
        int n = items.size();
        long best = 0;
        for (int mask = 0; mask < (1 << n); mask++) {
            long weight = 0;
            boolean feasible = true;
            for (int a = 0; a < n && feasible; a++) {
                if ((mask & (1 << a)) == 0) {
                    continue;
                }
                weight += items.get(a).weight();
                for (int b = a + 1; b < n; b++) {
                    if ((mask & (1 << b)) != 0
                            && IntervalConflictDetector.overlaps(items.get(a).interval(), items.get(b).interval())) {
                        feasible = false;
                        break;
                    }
                }
            }
            if (feasible) {
                best = Math.max(best, weight);
            }
        }
        return best;
    }
}