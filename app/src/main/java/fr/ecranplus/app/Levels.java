package fr.ecranplus.app;

/** Paliers de points et titres simples. */
public final class Levels {
    private Levels() {}

    public static final int[] MIN_POINTS = {0, 500, 1500, 3000, 6000, 12000};
    public static final String[] TITLES = {"Recrue", "Veilleur", "Sentinelle", "Gardien", "Maître", "Légende"};

    public static int indexFor(long totalPoints) {
        int index = 0;
        for (int i = 0; i < MIN_POINTS.length; i++) {
            if (totalPoints >= MIN_POINTS[i]) {
                index = i;
            }
        }
        return index;
    }

    public static int number(long totalPoints) {
        return indexFor(totalPoints) + 1;
    }

    public static String title(long totalPoints) {
        return TITLES[indexFor(totalPoints)];
    }

    public static boolean isMax(long totalPoints) {
        return indexFor(totalPoints) == MIN_POINTS.length - 1;
    }

    public static long nextThreshold(long totalPoints) {
        int next = indexFor(totalPoints) + 1;
        return next < MIN_POINTS.length ? MIN_POINTS[next] : -1L;
    }

    public static String nextTitle(long totalPoints) {
        int next = indexFor(totalPoints) + 1;
        return next < TITLES.length ? TITLES[next] : null;
    }

    public static float levelProgress(long totalPoints) {
        int index = indexFor(totalPoints);
        if (index + 1 >= MIN_POINTS.length) {
            return 1f;
        }
        long start = MIN_POINTS[index];
        long end = MIN_POINTS[index + 1];
        return (float) (totalPoints - start) / (float) (end - start);
    }
}
