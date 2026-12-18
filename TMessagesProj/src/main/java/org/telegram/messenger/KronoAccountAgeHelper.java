package org.telegram.messenger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Estimates approximate Telegram user account registration date from the monotonically
 * increasing numeric User ID using historical anchor points.
 */
public final class KronoAccountAgeHelper {

    // Known (userId, unixEpochSeconds) anchor milestones in Telegram's ID allocation history.
    private static final long[][] ANCHORS = new long[][]{
            {2768409L, 1383264000L},      // Nov 2013
            {7679610L, 1388534400L},      // Jan 2014
            {11538514L, 1391212800L},     // Feb 2014
            {15835244L, 1393632000L},     // Mar 2014
            {23646077L, 1396310400L},     // Apr 2014
            {38015510L, 1401580800L},     // Jun 2014
            {44653924L, 1406851200L},     // Aug 2014
            {52041200L, 1412121600L},     // Oct 2014
            {62000000L, 1417392000L},     // Dec 2014
            {85000000L, 1425168000L},     // Mar 2015
            {108000000L, 1433116800L},    // Jun 2015
            {138000000L, 1441065600L},    // Sep 2015
            {175000000L, 1451606400L},    // Jan 2016
            {225000000L, 1464739200L},    // Jun 2016
            {290000000L, 1483228800L},    // Jan 2017
            {380000000L, 1496275200L},    // Jun 2017
            {480000000L, 1514764800L},    // Jan 2018
            {610000000L, 1527811200L},    // Jun 2018
            {760000000L, 1546300800L},    // Jan 2019
            {900000000L, 1559347200L},    // Jun 2019
            {1080000000L, 1577836800L},   // Jan 2020
            {1280000000L, 1590969600L},   // Jun 2020
            {1550000000L, 1609459200L},   // Jan 2021
            {1880000000L, 1622505600L},   // Jun 2021
            {2200000000L, 1640995200L},   // Jan 2022
            {5000000000L, 1643673600L},   // Feb 2022 (64-bit ID jump)
            {5350000000L, 1654041600L},   // Jun 2022
            {5850000000L, 1672531200L},   // Jan 2023
            {6250000000L, 1685577600L},   // Jun 2023
            {6750000000L, 1704067200L},   // Jan 2024
            {7150000000L, 1717200000L},   // Jun 2024
            {7600000000L, 1735689600L},   // Jan 2025
            {7950000000L, 1748736000L},   // Jun 2025
            {8300000000L, 1767225600L},   // Jan 2026
            {8700000000L, 1780272000L}    // Jun 2026
    };

    private KronoAccountAgeHelper() {
    }

    /**
     * Returns a localized approximate creation date string for a positive Telegram User ID,
     * or null if the ID is invalid / not a standard user ID.
     */
    public static String estimateCreationDate(long userId) {
        if (userId <= 0) {
            return null;
        }
        Locale appLoc = LocaleController.getInstance().getCurrentLocale();
        SimpleDateFormat monthYear = new SimpleDateFormat("MMM yyyy", appLoc != null ? appLoc : Locale.getDefault());
        long firstId = ANCHORS[0][0];
        long firstTs = ANCHORS[0][1];
        if (userId < firstId) {
            return LocaleController.formatString(R.string.KronoAccountAgeBefore, monthYear.format(new Date(firstTs * 1000L)));
        }
        long lastId = ANCHORS[ANCHORS.length - 1][0];
        long lastTs = ANCHORS[ANCHORS.length - 1][1];
        if (userId > lastId) {
            return LocaleController.formatString(R.string.KronoAccountAgeAfter, monthYear.format(new Date(lastTs * 1000L)));
        }
        for (int i = 0; i < ANCHORS.length - 1; i++) {
            long id0 = ANCHORS[i][0];
            long id1 = ANCHORS[i + 1][0];
            if (userId >= id0 && userId <= id1) {
                double ratio = id1 == id0 ? 0.0 : (double) (userId - id0) / (double) (id1 - id0);
                long ts = ANCHORS[i][1] + Math.round(ratio * (ANCHORS[i + 1][1] - ANCHORS[i][1]));
                return LocaleController.formatString(R.string.KronoAccountAgeApprox, monthYear.format(new Date(ts * 1000L)));
            }
        }
        return null;
    }
}
