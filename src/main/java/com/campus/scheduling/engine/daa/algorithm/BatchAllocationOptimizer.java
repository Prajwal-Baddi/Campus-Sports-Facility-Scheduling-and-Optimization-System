package com.campus.scheduling.engine.daa.algorithm;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import com.campus.scheduling.engine.daa.model.TimeInterval;

/**
 * Optimal selection of non-overlapping requests for a single facility and date.
 */
public final class BatchAllocationOptimizer {

    /** Largest number of items accepted in one call. */
    public static final int MAX_ITEMS = 200;

    private BatchAllocationOptimizer() {
    }

    /**
     * A request competing for the resource.
     *
     * @param index    position in the submitted batch (used for tie-breaking and reporting)
     * @param interval requested half-open interval
     * @param weight   priority weight (non-negative)
     */
    public record Item(int index, TimeInterval interval, int weight) {

        public Item {
            Objects.requireNonNull(interval, "interval");
            if (weight < 0) {
                throw new IllegalArgumentException("Weight must not be negative.");
            }
        }
    }

    /**
     * @param items competing items for one facility and date (at most {@value #MAX_ITEMS})
     * @return the indexes of the selected items; selected items never overlap
     */
    public static Set<Integer> selectBest(Collection<Item> items) {
        if (items.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("At most " + MAX_ITEMS + " items can be optimized at once.");
        }
        List<Item> sorted = items.stream()
                .sorted(Comparator.comparing((Item item) -> item.interval().end())
                        .thenComparing(item -> item.interval().start())
                        .thenComparingInt(Item::index))
                .toList();

        int n = sorted.size();
        Score[] best = new Score[n + 1];
        int[] compatible = new int[n + 1];
        best[0] = Score.ZERO;

        for (int j = 1; j <= n; j++) {
            Item current = sorted.get(j - 1);
            int latestCompatible = 0;
            for (int i = j - 1; i >= 1; i--) {
                // Half-open intervals: an item ending exactly at the start of the current one is compatible.
                if (!sorted.get(i - 1).interval().end().isAfter(current.interval().start())) {
                    latestCompatible = i;
                    break;
                }
            }
            compatible[j] = latestCompatible;
            Score taking = best[latestCompatible].plus(current);
            best[j] = taking.compareTo(best[j - 1]) > 0 ? taking : best[j - 1];
        }

        Set<Integer> selected = new TreeSet<>();
        int j = n;
        while (j > 0) {
            Item current = sorted.get(j - 1);
            Score taking = best[compatible[j]].plus(current);
            if (taking.compareTo(best[j - 1]) > 0) {
                selected.add(current.index());
                j = compatible[j];
            } else {
                j--;
            }
        }
        return selected;
    }

    /** Lexicographic score; a larger value is better. */
    private record Score(long weight, int count, long indexSum) implements Comparable<Score> {

        static final Score ZERO = new Score(0, 0, 0);

        Score plus(Item item) {
            return new Score(weight + item.weight(), count + 1, indexSum + item.index());
        }

        @Override
        public int compareTo(Score other) {
            int byWeight = Long.compare(weight, other.weight);
            if (byWeight != 0) {
                return byWeight;
            }
            int byCount = Integer.compare(count, other.count);
            if (byCount != 0) {
                return byCount;
            }
            // A smaller sum of submission indexes means earlier submissions, which is better.
            return Long.compare(other.indexSum, indexSum);
        }
    }
}