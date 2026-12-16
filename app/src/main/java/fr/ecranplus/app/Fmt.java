package fr.ecranplus.app;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Petits utilitaires de formatage en français. */
public final class Fmt {
    private Fmt() {}

    /** Chronomètre HH:MM:SS. */
    public static String clock(long ms) {
        long totalSec = Math.max(0L, ms) / 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d",
                totalSec / 3600L, (totalSec % 3600L) / 60L, totalSec % 60L);
    }

    /** "3 h 00" ou "45 min". */
    public static String goalLabel(int minutes) {
        if (minutes >= 60) {
            return String.format(Locale.FRANCE, "%d h %02d", minutes / 60, minutes % 60);
        }
        return minutes + " min";
    }

    /** "2 h 14" ou "12 min". */
    public static String durationFromMs(long ms) {
        long minutes = Math.max(0L, ms) / 60000L;
        if (minutes >= 60) {
            return String.format(Locale.FRANCE, "%d h %02d", minutes / 60, minutes % 60);
        }
        return minutes + " min";
    }

    /** Format court pour le graphique : "2h14" ou "45m". */
    public static String chartDuration(long ms) {
        long minutes = Math.max(0L, ms) / 60000L;
        if (minutes >= 60) {
            return String.format(Locale.FRANCE, "%dh%02d", minutes / 60, minutes % 60);
        }
        return minutes + "m";
    }

    /** Regroupe les milliers avec une espace : "4 128". */
    public static String group(long value) {
        boolean negative = value < 0;
        String digits = Long.toString(Math.abs(value));
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int i = digits.length() - 1; i >= 0; i--) {
            sb.append(digits.charAt(i));
            count++;
            if (count % 3 == 0 && i > 0) {
                sb.append(' ');
            }
        }
        if (negative) {
            sb.append('-');
        }
        return sb.reverse().toString();
    }

    /** "MAR. 16 DÉC." */
    public static String dateLabel(long now) {
        SimpleDateFormat f = new SimpleDateFormat("EEE d MMM", Locale.FRENCH);
        return f.format(new Date(now)).replace(".", "").toUpperCase(Locale.FRENCH);
    }

    /** "1 h 12 restantes" ou "< 1 min restante". */
    public static String remainingLabel(long remainingMs) {
        if (remainingMs <= 0L) {
            return "Objectif atteint";
        }
        if (remainingMs < 60000L) {
            return "< 1 min restante";
        }
        return durationFromMs(remainingMs) + " restantes";
    }
}
